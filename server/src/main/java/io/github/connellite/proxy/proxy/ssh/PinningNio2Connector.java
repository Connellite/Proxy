package io.github.connellite.proxy.proxy.ssh;

import io.github.connellite.proxy.proxy.outbound.OutboundRoute;
import org.apache.sshd.common.AttributeRepository;
import org.apache.sshd.common.PropertyResolver;
import org.apache.sshd.common.io.DefaultIoConnectFuture;
import org.apache.sshd.common.io.IoConnectFuture;
import org.apache.sshd.common.io.IoHandler;
import org.apache.sshd.common.io.nio2.Nio2Connector;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactory;

import java.io.IOException;
import java.net.SocketAddress;
import java.nio.channels.AsynchronousChannelGroup;
import java.nio.channels.AsynchronousSocketChannel;
import java.util.concurrent.ExecutorService;

/**
 * SSHD connector that pins the socket before connect. An unresolved name is resolved here when
 * the DNS option is on, so the JDK resolver is not the one that looks the name up.
 */
final class PinningNio2Connector extends Nio2Connector {

    PinningNio2Connector(Nio2ServiceFactory factory, PropertyResolver propertyResolver, IoHandler handler,
                         AsynchronousChannelGroup group, ExecutorService resumeTasks) {
        super(factory, propertyResolver, handler, group, resumeTasks);
    }

    @Override
    public IoConnectFuture connect(SocketAddress address, AttributeRepository context, SocketAddress localAddress) {
        try {
            return super.connect(OutboundRoute.rewrite(address), context, localAddress);
        } catch (IOException ex) {
            IoConnectFuture future = new DefaultIoConnectFuture(address, null);
            future.setException(ex);
            return future;
        }
    }

    @Override
    protected AsynchronousSocketChannel openAsynchronousSocketChannel(SocketAddress address,
                                                                      AsynchronousChannelGroup group)
            throws IOException {
        AsynchronousSocketChannel channel = super.openAsynchronousSocketChannel(address, group);
        OutboundRoute.pin(channel, address);
        return channel;
    }
}
