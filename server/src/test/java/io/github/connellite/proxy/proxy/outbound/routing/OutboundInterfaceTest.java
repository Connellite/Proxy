package io.github.connellite.proxy.proxy.outbound.routing;

import io.github.connellite.proxy.proxy.outbound.OutboundRoute;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.nio.NioEventLoopGroup;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.channels.SocketChannel;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class OutboundInterfaceTest {

    @Test
    void routedTcpConnectsAndExposesTheSocketForPinningAndTtl() throws Exception {
        NioEventLoopGroup group = new NioEventLoopGroup(1);
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Channel channel = OutboundRoute.tcp(group)
                    .handler(new ChannelInboundHandlerAdapter())
                    .connect(server.getLocalSocketAddress()).sync().channel();
            try {
                assertThat(channel).isInstanceOf(OutboundRouting.RoutedNioSocketChannel.class);
                SocketChannel socket = (SocketChannel) OutboundPin.javaChannel(channel);
                assertThat(socket.getRemoteAddress()).isEqualTo(server.getLocalSocketAddress());
            } finally {
                channel.close().sync();
            }
        } finally {
            group.shutdownGracefully(0, 5, TimeUnit.SECONDS).sync();
        }
    }

    @Test
    void ipv4IndexIsNetworkByteOrder() {
        assertThat(OutboundAddresses.ipv4InterfaceIndex(1)).isEqualTo(Integer.reverseBytes(1));
        assertThat(OutboundAddresses.ipv4InterfaceIndex(0x01020304)).isEqualTo(0x04030201);
    }

    @Test
    void loopbackDestinationsAreNotPinned() {
        assertThat(OutboundAddresses.loopback(new InetSocketAddress("127.0.0.1", 80))).isTrue();
        assertThat(OutboundAddresses.loopback(new InetSocketAddress("::1", 80))).isTrue();
        assertThat(OutboundAddresses.loopback(InetSocketAddress.createUnresolved("localhost", 80))).isTrue();
        assertThat(OutboundAddresses.loopback(InetSocketAddress.createUnresolved("example.com", 80))).isFalse();
        assertThat(OutboundAddresses.loopback(new InetSocketAddress("8.8.8.8", 53))).isFalse();
    }
}
