package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.webproxy.wisp.WispTcpStream;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.graalvm.polyglot.proxy.ProxyObject;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

// Each context and all its JS promise callbacks stay on the endpoint's ordered worker.
final class WispSession implements AutoCloseable {
    // ProxyExecutable and ProxyObject expose the adapter without reflective access to Java members.
    private final Context js = Context.newBuilder("js")
            .allowHostAccess(HostAccess.NONE)
            .option("engine.WarnInterpreterOnly", "false")
            .build();
    private final Value bindings = js.getBindings("js");

    private final Set<WispTcpStream> streams = new HashSet<>();
    private boolean closed;
    private ChannelFuture lastWrite;

    private final ChannelHandlerContext ctx;
    private final AuthenticatedSession user;
    private final ProxyMetrics metrics;

    private void account(int up, int down) {
        metrics.recordTraffic(user.userId(), up, down);
        if (!metrics.allowMoreTraffic(user)) ctx.close();
    }

    private void complete(CompletableFuture<?> future, Executor owner, Value ok, Value error) {
        future.whenCompleteAsync((data, cause) -> {
            if (closed) return;
            if (cause != null) error.executeVoid(cause.toString());
            else if (data instanceof byte[] bytes) {
                account(0, bytes.length);
                ok.executeVoid(array(bytes));
            } else ok.executeVoid((Object) null);
            check();
        }, owner).exceptionally(ex -> {
            ctx.close();
            return null;
        });
    }

    WispSession(ChannelHandlerContext ctx, ProxyMetrics metrics, OutboundConnector connector, String script) {
        this.ctx = ctx;
        this.metrics = metrics;
        this.user = ctx.channel().attr(WebProxyHttp.USER).get();
        Executor owner = ctx.executor();
        bindings.putMember("dial", (ProxyExecutable) args -> {
            if (streams.size() >= 128 || !metrics.allowMoreTraffic(user)) {
                throw new IllegalStateException("Stream limit reached");
            }
            String address = publicAddress(args[0].asString());
            WispTcpStream stream = new WispTcpStream(ctx.channel(), connector, address, args[1].asInt(),
                    (host, port) -> true);
            streams.add(stream);
            complete(stream.connected(), owner, args[2], args[3]);
            return ProxyObject.fromMap(Map.of(
                "read", (ProxyExecutable) a -> {
                    // Wait for the previous frame to pass traffic shaping before requesting more TCP data.
                    Value ok = a[0];
                    Value error = a[1];
                    if (lastWrite == null || lastWrite.isSuccess()) {
                        complete(stream.receive(), owner, ok, error);
                    } else {
                        lastWrite.addListener(future -> owner.execute(() -> {
                            if (!closed && future.isSuccess() && streams.contains(stream)) {
                                complete(stream.receive(), owner, ok, error);
                            }
                        }));
                    }
                    return null;
                },
                "write", (ProxyExecutable) a -> {
                    byte[] bytes = new byte[(int) a[0].getArraySize()];
                    for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) a[0].getArrayElement(i).asInt();
                    complete(stream.send(bytes).thenRunAsync(() -> account(bytes.length, 0), owner), owner, a[1], a[2]);
                    return null;
                },
                "close", (ProxyExecutable) a -> {
                    streams.remove(stream);
                    stream.close();
                    return null;
                }));
        });
        bindings.putMember("emit", (ProxyExecutable) args -> {
            Value data = args[0];
            byte[] bytes = new byte[(int) data.getArraySize()];
            for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) data.getArrayElement(i).asInt();
            lastWrite = ctx.writeAndFlush(Unpooled.wrappedBuffer(bytes));
            lastWrite.addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
            return null;
        });
        bindings.putMember("id", UUID.randomUUID().toString());
        js.eval("js", """
            // Wisp's default console includes destination names and user-controlled text.
            globalThis.console = {log() {}, info() {}, warn() {}, error() {}, debug() {}};
            globalThis.crypto = {randomUUID: () => id};
            globalThis.clearInterval = () => {};
            globalThis.TextEncoder = class {
                encode(s) { return Uint8Array.from(unescape(encodeURIComponent(s)), c => c.charCodeAt(0)); }
            };
            globalThis.TextDecoder = class {
                decode(b) { return decodeURIComponent(escape(String.fromCharCode(...b))); }
            };
            """);
        try {
            js.eval("js", script);
            check();
        } catch (RuntimeException ex) {
            js.close();
            throw ex;
        }
    }

    private Value array(byte[] packet) {
        Value data = js.eval("js", "Uint8Array").newInstance(packet.length);
        for (int i = 0; i < packet.length; i++) data.setArrayElement(i, packet[i] & 255);
        return data;
    }

    void receive(byte[] packet) {
        bindings.getMember("receive").executeVoid(array(packet));
        check();
    }


    private void check() {
        if (bindings.hasMember("failure")) throw new IllegalStateException("Wisp failed");
    }

    @Override
    public void close() {
        closed = true;
        try {
            bindings.getMember("finish").executeVoid();
        } finally {
            streams.forEach(WispTcpStream::close);
            js.close();
        }
    }

    // Pass the checked address, not a name which may resolve differently on the next lookup.
    static String publicAddress(String host) {
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                byte[] raw = address.getAddress();
                if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress() || address.isMulticastAddress()) continue;
                if (raw.length == 16 && (raw[0] & 0xe0) != 0x20) continue;
                if (raw.length == 4 && (raw[0] == 0 || (raw[0] & 255) >= 240
                        || raw[0] == 100 && (raw[1] & 0xc0) == 64)) continue;
                return address.getHostAddress();
            }
        } catch (UnknownHostException ignored) {
            // Report the same rejection to the guest for unreachable and reserved destinations.
        }
        throw new IllegalArgumentException("Destination not available");
    }
}
