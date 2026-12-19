package io.github.connellite.proxy.proxy.outbound.dns;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.proxy.outbound.routing.OutboundRouting.Selected;
import org.junit.jupiter.api.Test;
import org.xbill.DNS.Type;

import java.io.IOException;
import java.net.InetAddress;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboundDnsResolverTest {

    private final AtomicLong clock = new AtomicLong();
    private final PinnedDnsQuery query = mock(PinnedDnsQuery.class);
    private final OutboundDnsResolver resolver = new OutboundDnsResolver(AppSettings::new, () -> 500, query, clock::get);

    @Test
    void cacheSeparatesAdaptersServersAndHostsAndExpiresAtSixtySeconds() throws Exception {
        InetAddress ip = InetAddress.getByName("192.0.2.1");
        Selected first = new Selected("a", 1, ip, null);
        Selected second = new Selected("b", 2, ip, null);
        when(query.lookup(anyString(), eq(Type.A), any(), eq(500), any())).thenReturn(ip);

        resolver.lookup("example.test", first, "192.0.2.2");
        clock.set(TimeUnit.SECONDS.toNanos(59));
        assertThat(resolver.lookup("EXAMPLE.TEST", first, "192.0.2.2")).isEqualTo(ip);
        verify(query).lookup(anyString(), eq(Type.A), any(), eq(500), any());
        resolver.lookup("other.test", first, "192.0.2.2");
        resolver.lookup("example.test", second, "192.0.2.2");
        resolver.lookup("example.test", first, "192.0.2.3");
        clock.set(TimeUnit.SECONDS.toNanos(60));
        resolver.lookup("example.test", first, "192.0.2.2");
        verify(query, times(5)).lookup(anyString(), eq(Type.A), any(), eq(500), any());
    }

    @Test
    void triesIpv4BeforeIpv6AndPropagatesQueryFailures() throws Exception {
        InetAddress ip = InetAddress.getByName("2001:db8::1");
        InetAddress server = InetAddress.getByName("192.0.2.2");
        Selected both = new Selected("a", 1, server, ip);
        when(query.lookup("example.test", Type.AAAA, server, 500, both)).thenReturn(ip);
        assertThat(resolver.lookup("example.test", both, "192.0.2.2")).isEqualTo(ip);
        var order = inOrder(query);
        order.verify(query).lookup("example.test", Type.A, server, 500, both);
        order.verify(query).lookup("example.test", Type.AAAA, server, 500, both);

        Selected v6 = new Selected("b", 2, null, ip);
        when(query.lookup("example.test", Type.AAAA, server, 500, v6)).thenThrow(new IOException("timeout"));
        assertThatThrownBy(() -> resolver.lookup("example.test", v6, "192.0.2.2"))
                .isInstanceOf(IOException.class).hasMessage("timeout");
        order.verify(query).lookup("example.test", Type.AAAA, server, 500, v6);
        order.verifyNoMoreInteractions();
    }
}
