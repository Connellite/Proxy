package io.github.connellite.proxy.dns.utils;

import io.github.connellite.proxy.dns.DnsRelaySnapshot;
import io.github.connellite.proxy.model.RelayRouteMode;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainNamesTest {

    @Test
    void exactNamesDoNotMatchEachOther() {
        assertThat(DomainHostNameUtils.normalizePattern("ip.example.ru")).isEqualTo("ip.example.ru");
        assertThat(DomainHostNameUtils.normalizePattern("IP.Example.FR.")).isEqualTo("ip.example.fr");
        assertThat(DomainHostNameUtils.matches("ip.example.ru", "ip.example.fr")).isFalse();
        assertThat(DomainHostNameUtils.matches("ip.example.ru", "ip.example.ru")).isTrue();
        assertThat(DomainHostNameUtils.matches("ip.example.ru.", "ip.example.ru.")).isTrue();
    }

    @Test
    void wildcardDoesNotMatchApexOrADifferentSuffix() {
        assertThat(DomainHostNameUtils.matches("*.example.com", "example.com")).isFalse();
        assertThat(DomainHostNameUtils.matches("*.example.com", "notexample.com")).isFalse();
        assertThat(DomainHostNameUtils.matches("*.example.com", "a.example.com")).isTrue();
        assertThat(DomainHostNameUtils.matches("*.example.com", "a.b.example.com")).isTrue();
        assertThatThrownBy(() -> DomainHostNameUtils.normalizePattern("*example.com"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DomainHostNameUtils.normalizePattern("ex*.com"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exactRouteBeatsWildcard() throws Exception {
        InetAddress relay = InetAddress.getByName("203.0.113.10");
        DnsRelaySnapshot.Route exact = new DnsRelaySnapshot.Route("ip.example.ru", RelayRouteMode.RELAY, "origin.example", null, null);
        DnsRelaySnapshot.Route mask = new DnsRelaySnapshot.Route("*.example.ru", RelayRouteMode.ADDRESS, null, null, relay);
        DnsRelaySnapshot snapshot = DnsRelaySnapshot.builder()
                .routes(List.of(mask, exact))
                .advertisedAddress(relay)
                .dnsEnabled(true)
                .tcpEnabled(true)
                .build();
        assertThat(snapshot.match("ip.example.ru.").getMode()).isEqualTo(RelayRouteMode.RELAY);
        assertThat(snapshot.match("other.example.ru").getMode()).isEqualTo(RelayRouteMode.ADDRESS);
    }
}
