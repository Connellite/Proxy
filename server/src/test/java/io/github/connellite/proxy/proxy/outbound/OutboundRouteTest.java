package io.github.connellite.proxy.proxy.outbound;

import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.service.SettingsService;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.channel.socket.DatagramPacket;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.DatagramChannel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboundRouteTest {

    @Test
    void routeReadsSettingsOnEachConnectionAndNeverFallsBackForMissingAdapter() throws Exception {
        Object previous = ReflectionTestUtils.getField(OutboundRoute.class, "current");
        InetSocketAddress remote = new InetSocketAddress("192.0.2.1", 443);
        InetSocketAddress local = new InetSocketAddress("127.0.0.1", 443);
        try (DatagramChannel udp = DatagramChannel.open()) {
            ReflectionTestUtils.setField(OutboundRoute.class, "current", null);
            assertThat(OutboundRoute.active()).isFalse();
            assertThat(OutboundRoute.bindAddress(remote)).isNull();
            assertThat(OutboundRoute.resolveNow("192.0.2.1", 443)).isEqualTo(remote);

            ChannelHandler earlyHandler = OutboundRoute.pinHandler();
            SettingsService service = mock(SettingsService.class);
            AppSettings settings = new AppSettings();
            when(service.get()).thenReturn(settings);
            new OutboundRoute(service, new ProxyProperties());
            assertThat(OutboundRoute.dnsOn()).isFalse();
            OutboundRoute.pin(udp, remote);

            settings.setOutboundInterface("missing-outbound-test-adapter");
            settings.setOutboundInterfaceDns(true);
            assertThat(OutboundRoute.active()).isTrue();
            EmbeddedChannel channel = new EmbeddedChannel(earlyHandler);
            ByteBuf payload = Unpooled.buffer().writeByte(1);
            try {
                assertThatThrownBy(() -> channel.writeOutbound(new DatagramPacket(payload, remote)))
                        .isInstanceOf(IOException.class).hasMessageContaining("not available");
                assertThat(payload.refCnt()).isZero();
            } finally {
                channel.finishAndReleaseAll();
            }
            assertThat(OutboundRoute.dnsOn()).isTrue();
            assertThat(OutboundRoute.bindAddress(local)).isNull();
            OutboundRoute.pin(udp, local);
            assertThat(OutboundRoute.rewrite(remote)).isSameAs(remote);
            assertThatThrownBy(() -> OutboundRoute.pin(udp, remote))
                    .isInstanceOf(IOException.class).hasMessageContaining("not available");
            assertThatThrownBy(() -> OutboundRoute.resolveNow("example.invalid", 443))
                    .isInstanceOf(IOException.class).hasMessageContaining("not available");

            settings.setOutboundInterface("");
            assertThat(OutboundRoute.dnsOn()).isFalse();
            assertThat(OutboundRoute.bindAddress(remote)).isNull();
        } finally {
            ReflectionTestUtils.setField(OutboundRoute.class, "current", previous);
        }
    }
}
