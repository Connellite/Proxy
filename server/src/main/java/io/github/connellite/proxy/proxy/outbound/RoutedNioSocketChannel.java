package io.github.connellite.proxy.proxy.outbound;

import io.netty.channel.socket.nio.NioSocketChannel;

import java.net.SocketAddress;

/**
 * Client TCP channel. Pins the socket to the selected outbound interface before connect.
 * Loopback and an empty interface setting connect as usual.
 */
public class RoutedNioSocketChannel extends NioSocketChannel {

    @Override
    protected boolean doConnect(SocketAddress remoteAddress, SocketAddress localAddress) throws Exception {
        OutboundRoute.pin(this, remoteAddress);
        return super.doConnect(remoteAddress, localAddress);
    }
}
