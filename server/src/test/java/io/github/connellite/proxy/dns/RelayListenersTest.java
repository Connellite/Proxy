package io.github.connellite.proxy.dns;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RelayListenersTest {

    @Test
    void dohCannotShareTheTcpRelaySocket() {
        assertThat(DnsRelayRouteService.sameEndpoint("0.0.0.0", 443, "0.0.0.0", 443)).isTrue();
        assertThat(DnsRelayRouteService.sameEndpoint("0.0.0.0", 8443, "0.0.0.0", 443)).isFalse();
        assertThat(DnsRelayRouteService.sameEndpoint("127.0.0.1", 443, "0.0.0.0", 443)).isFalse();
    }

    @Test
    void addressIsALiteralAndNotAnyLocal() {
        assertThat(DnsRelayCatalog.parseAddress("203.0.113.10")).isNotNull();
        assertThat(DnsRelayCatalog.parseAddress("2001:db8::1")).isNotNull();
        assertThat(DnsRelayCatalog.parseAddress("example.com")).isNull();
        assertThat(DnsRelayCatalog.parseAddress("0.0.0.0")).isNull();
        assertThat(DnsRelayCatalog.parseAddress("::")).isNull();
    }
}
