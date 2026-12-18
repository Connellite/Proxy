package io.github.connellite.proxy.proxy.socks;

import io.github.connellite.proxy.proxy.RelayHandler;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import lombok.extern.slf4j.Slf4j;

/**
 * Replies that arrive on the interface-pinned SOCKS5 UDP socket.
 */
@Slf4j
final class Socks5UdpRemoteHandler extends SimpleChannelInboundHandler<DatagramPacket> {

    private final Socks5UdpRelayHandler relay;
    private final Channel clientUdp;

    Socks5UdpRemoteHandler(Socks5UdpRelayHandler relay, Channel clientUdp) {
        this.relay = relay;
        this.clientUdp = clientUdp;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) {
        relay.handleRemote(clientUdp, packet);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.debug("SOCKS5 UDP remote error: {}", cause.toString());
        ctx.close();
        RelayHandler.closeOnFlush(clientUdp);
    }
}
