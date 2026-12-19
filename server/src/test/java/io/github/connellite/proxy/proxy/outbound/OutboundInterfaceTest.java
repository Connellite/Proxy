package io.github.connellite.proxy.proxy.outbound;

import io.github.connellite.proxy.dto.AppSettings;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.nio.NioEventLoopGroup;
import org.junit.jupiter.api.Test;
import org.xbill.DNS.ARecord;
import org.xbill.DNS.DClass;
import org.xbill.DNS.Message;
import org.xbill.DNS.Name;
import org.xbill.DNS.Section;
import org.xbill.DNS.Type;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.channels.SocketChannel;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboundInterfaceTest {

    @Test
    void routedTcpConnectsAndExposesTheSocketForPinningAndTtl() throws Exception {
        NioEventLoopGroup group = new NioEventLoopGroup(1);
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Channel channel = OutboundRoute.tcp(group)
                    .handler(new ChannelInboundHandlerAdapter())
                    .connect(server.getLocalSocketAddress()).sync().channel();
            try {
                assertThat(channel).isInstanceOf(RoutedNioSocketChannel.class);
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

    @Test
    void dnsAnswerReadsTheAddress() throws Exception {
        Name name = Name.fromString("example.com.");
        Message response = new Message();
        response.getHeader().setID(7);
        response.addRecord(new ARecord(name, DClass.IN, 60, InetAddress.getByName("1.2.3.4")), Section.ANSWER);
        InetAddress address = PinnedDnsMessages.answer(response.toWire(), Type.A, 7);
        assertThat(address.getHostAddress()).isEqualTo("1.2.3.4");
    }

    @Test
    void saveRejectsDnsWithoutAnInterface() {
        AppSettings settings = new AppSettings();
        settings.setOutboundInterface("");
        settings.setOutboundInterfaceDns(true);
        settings.setOutboundInterfaceDnsServer("1.1.1.1");
        assertThatThrownBy(() -> OutboundInterfaceSettings.normalize(settings))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("network interface");
    }

    @Test
    void saveRejectsADnsHostname() {
        AppSettings settings = new AppSettings();
        settings.setOutboundInterface("eth0");
        settings.setOutboundInterfaceDns(true);
        settings.setOutboundInterfaceDnsServer("one.one.one.one");
        assertThatThrownBy(() -> OutboundInterfaceSettings.normalize(settings))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("IP address");
    }

    @Test
    void emptyDnsServerBecomesTheDefaultLiteral() {
        AppSettings settings = new AppSettings();
        settings.setOutboundInterface("eth0");
        settings.setOutboundInterfaceDns(true);
        settings.setOutboundInterfaceDnsServer("  ");
        OutboundInterfaceSettings.normalize(settings);
        assertThat(settings.getOutboundInterfaceDnsServer()).isEqualTo("1.1.1.1");
        assertThat(settings.getOutboundInterface()).isEqualTo("eth0");
    }
}
