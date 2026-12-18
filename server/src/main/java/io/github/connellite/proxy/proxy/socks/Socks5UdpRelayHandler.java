package io.github.connellite.proxy.proxy.socks;

import com.google.common.net.InetAddresses;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.proxy.RelayHandler;
import io.github.connellite.proxy.proxy.outbound.OutboundRoute;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.UserConnectionLog;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import io.netty.util.ReferenceCountUtil;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Relays SOCKS5 UDP ASSOCIATE datagrams for one TCP control connection.
 */
@Slf4j
final class Socks5UdpRelayHandler extends SimpleChannelInboundHandler<DatagramPacket> {

    private final Channel tcpControl;
    private final ProxyMetrics metrics;
    private final UserConnectionLog connectionLog;
    private final AuthenticatedSession session;
    private final String userId;

    private volatile InetSocketAddress clientEndpoint;
    private volatile Channel remoteUdp;
    private UserConnectionLog.Tracker tracker;

    Socks5UdpRelayHandler(Channel tcpControl, AuthenticatedSession session, ProxyMetrics metrics,
                          UserConnectionLog connectionLog) {
        this.tcpControl = Objects.requireNonNull(tcpControl, "tcpControl");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
        this.connectionLog = Objects.requireNonNull(connectionLog, "connectionLog");
        this.session = session;
        this.userId = session == null ? null : session.userId();
    }

    String getProtocol() {
        return "SOCKS5-UDP";
    }

    void setRemote(Channel remoteUdp) {
        this.remoteUdp = remoteUdp;
    }

    Channel remote() {
        return remoteUdp;
    }

    void opened() {
        if (tracker != null) {
            return;
        }
        InetSocketAddress client = tcpControl.remoteAddress() instanceof InetSocketAddress remote ? remote : null;
        tracker = connectionLog.open(client, userId, getProtocol());
        tcpControl.closeFuture().addListener(future -> tracker.finish("Connected"));
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        tcpControl.closeFuture().addListener(future -> ctx.close());
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) {
        InetSocketAddress sender = packet.sender();
        InetSocketAddress client = clientEndpoint;
        if (remoteUdp != null) {
            handleFromClient(ctx, packet, sender);
            return;
        }
        if (client == null || client.equals(sender)) {
            handleFromClient(ctx, packet, sender);
        } else {
            handleFromRemote(ctx.channel(), packet, sender, client);
        }
    }

    private void handleFromClient(ChannelHandlerContext ctx, DatagramPacket packet, InetSocketAddress sender) {
        ByteBuf content = packet.content();
        Socks5UdpMessages.Decoded decoded = null;
        try {
            decoded = Socks5UdpMessages.decode(content);
            if (clientEndpoint == null) {
                clientEndpoint = sender;
            }
            int payloadBytes = decoded.data().readableBytes();
            if (payloadBytes > 0) {
                metrics.recordTraffic(userId, payloadBytes, 0);
                if (tracker != null) {
                    tracker.addUp(payloadBytes);
                }
            }
            if (!metrics.allowMoreTraffic(session)) {
                ctx.close();
                RelayHandler.closeOnFlush(tcpControl);
                return;
            }
            sendToTarget(ctx, remoteUdp != null ? remoteUdp : ctx.channel(), decoded.destination(),
                    decoded.data().retain());
        } catch (Exception ex) {
            log.debug("Dropping invalid SOCKS5 UDP datagram from {}: {}", sender, ex.toString());
        } finally {
            if (decoded != null) {
                ReferenceCountUtil.release(decoded.data());
            }
        }
    }

    void handleRemote(Channel clientUdp, DatagramPacket packet) {
        InetSocketAddress client = clientEndpoint;
        if (client == null) {
            return;
        }
        handleFromRemote(clientUdp, packet, packet.sender(), client);
    }

    private void sendToTarget(ChannelHandlerContext ctx, Channel target, InetSocketAddress destination, ByteBuf payload) {
        if (destination.isUnresolved()) {
            String host = destination.getHostString();
            int port = destination.getPort();
            if (InetAddresses.isInetAddress(host)) {
                try {
                    target.writeAndFlush(new DatagramPacket(payload, OutboundRoute.resolveNow(host, port)));
                } catch (IOException ex) {
                    payload.release();
                    log.debug("SOCKS5 UDP address {} failed: {}", host, ex.toString());
                }
                return;
            }
            CompletableFuture.supplyAsync(() -> {
                try {
                    return OutboundRoute.resolveNow(host, port);
                } catch (IOException ex) {
                    throw new CompletionException(ex);
                }
            }).whenComplete((address, error) -> ctx.executor().execute(() -> {
                if (error != null || !target.isActive()) {
                    payload.release();
                    if (error != null) {
                        log.debug("SOCKS5 UDP resolve {} failed: {}", host, error.toString());
                    }
                    return;
                }
                target.writeAndFlush(new DatagramPacket(payload, address));
            }));
            return;
        }
        target.writeAndFlush(new DatagramPacket(payload, destination));
    }

    private void handleFromRemote(Channel replyOn, DatagramPacket packet,
                                  InetSocketAddress sender, InetSocketAddress client) {
        ByteBuf payload = packet.content();
        ByteBuf framed = null;
        try {
            int payloadBytes = payload.readableBytes();
            if (payloadBytes > 0) {
                metrics.recordTraffic(userId, 0, payloadBytes);
                if (tracker != null) {
                    tracker.addDown(payloadBytes);
                }
            }
            if (!metrics.allowMoreTraffic(session)) {
                replyOn.close();
                RelayHandler.closeOnFlush(tcpControl);
                return;
            }
            framed = Socks5UdpMessages.encode(payload, sender, payload);
            replyOn.writeAndFlush(new DatagramPacket(framed.retain(), client));
        } catch (Exception ex) {
            log.debug("Failed to wrap SOCKS5 UDP response from {}: {}", sender, ex.toString());
        } finally {
            ReferenceCountUtil.release(framed);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.debug("SOCKS5 UDP relay error: {}", cause.toString());
        ctx.close();
        RelayHandler.closeOnFlush(tcpControl);
    }
}
