package io.github.connellite.proxy.proxy.outbound.socket;

import io.github.connellite.proxy.proxy.outbound.OutboundRoute;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;

/**
 * {@link Socket} that binds to the selected outbound interface before connect.
 */
class OutboundPlainSocket extends Socket {

    @Override
    public void connect(SocketAddress endpoint, int timeout) throws IOException {
        SocketAddress target = endpoint;
        if (endpoint instanceof InetSocketAddress inet && inet.isUnresolved() && OutboundRoute.dnsOn()) {
            target = OutboundRoute.resolveNow(inet.getHostString(), inet.getPort());
        }
        InetAddress local = OutboundRoute.bindAddress(target);
        if (local != null && !isBound()) {
            bind(new InetSocketAddress(local, 0));
        }
        if (local != null) {
            OutboundRoute.pin(this, target);
        }
        super.connect(target, timeout);
    }
}
