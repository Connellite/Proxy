package io.github.connellite.proxy.webproxy.wisp;

import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.outbound.upstream.TunnelCallback;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.channels.ClosedChannelException;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiPredicate;

/**
 * One Wisp TCP stream. All state belongs to the WebSocket's Netty event loop.
 * The caller supplies the destination policy and owns the stream until close.
 */
@Slf4j
public final class WispTcpStream extends SimpleChannelInboundHandler<ByteBuf> implements AutoCloseable {
    private static final int BUFFER_LIMIT = 1024 * 1024;
    private final Channel inbound;
    private final Queue<byte[]> queue = new ArrayDeque<>();
    private final CompletableFuture<Void> connected = new CompletableFuture<>();
    private CompletableFuture<byte[]> reader;
    private Channel channel;
    private int buffered;
    private boolean ended;
    private boolean closed;

    public WispTcpStream(Channel inbound, OutboundConnector connector, String host, int port,
                         BiPredicate<String, Integer> allowed) {
        this.inbound = inbound;
        if (host == null || host.isBlank() || port < 1 || port > 65535 || !allowed.test(host, port)) {
            throw new IllegalArgumentException("Destination not allowed");
        }
        inbound.eventLoop().execute(() -> {
            if (closed || !inbound.isActive()) {
                terminate();
                return;
            }
            try {
                connector.openTunnel(inbound, host, port, new TunnelCallback() {
                    @Override public void onSuccess(Channel outbound) {
                        if (closed || !inbound.isActive() || connected.isDone()) {
                            outbound.close();
                            terminate();
                            return;
                        }
                        channel = outbound;
                        outbound.config().setAutoRead(false);
                        outbound.pipeline().addLast(WispTcpStream.this);
                        QuietCloseHandlerAdapter.installLast(outbound.pipeline());
                        connected.complete(null);
                    }
                    @Override public void onFailure(Throwable cause) {
                        log.debug("Wisp outbound connection failed", cause);
                        connected.completeExceptionally(cause);
                        terminate();
                    }
                });
            } catch (RuntimeException error) {
                connected.completeExceptionally(error);
                terminate();
            }
        });
    }

    public CompletableFuture<Void> connected() {
        return connected;
    }

    public CompletableFuture<Void> send(byte[] data) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        inbound.eventLoop().execute(() -> {
            if (closed || ended || channel == null) {
                result.completeExceptionally(new ClosedChannelException());
            } else if (data.length > BUFFER_LIMIT) {
                result.completeExceptionally(new IOException("Wisp message too large"));
                terminate();
            } else {
                channel.writeAndFlush(Unpooled.wrappedBuffer(data)).addListener(future -> {
                    if (future.isSuccess()) result.complete(null);
                    else result.completeExceptionally(future.cause());
                });
            }
        });
        return result;
    }

    public CompletableFuture<byte[]> receive() {
        CompletableFuture<byte[]> result = new CompletableFuture<>();
        inbound.eventLoop().execute(() -> {
            if (reader != null) {
                result.completeExceptionally(new IllegalStateException("Concurrent read"));
            } else if (!queue.isEmpty()) {
                byte[] next = queue.remove();
                buffered -= next.length;
                result.complete(next);
            } else if (closed || ended || channel == null) {
                result.complete(null);
            } else {
                reader = result;
                channel.read();
            }
        });
        return result;
    }

    @Override protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) {
        if (closed) return;
        if (msg.readableBytes() > BUFFER_LIMIT - buffered) {
            terminate();
            return;
        }
        byte[] bytes = new byte[msg.readableBytes()];
        msg.readBytes(bytes);
        if (reader == null) {
            queue.add(bytes);
            buffered += bytes.length;
        } else {
            completeRead(bytes);
        }
    }

    private void completeRead(byte[] data) {
        CompletableFuture<byte[]> pending = reader;
        reader = null;
        if (pending != null) pending.complete(data);
    }

    @Override public void channelInactive(ChannelHandlerContext ctx) {
        ended = true;
        completeRead(null);
        ctx.fireChannelInactive();
    }

    @Override public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        terminate();
    }

    private void terminate() {
        if (closed) return;
        closed = true;
        connected.completeExceptionally(new ClosedChannelException());
        queue.clear();
        buffered = 0;
        completeRead(null);
        if (channel != null) channel.close();
    }

    @Override public void close() {
        inbound.eventLoop().execute(this::terminate);
    }
}
