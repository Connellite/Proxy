package io.github.connellite.proxy.dns;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.DnsAllow;
import io.github.connellite.proxy.model.DohAllow;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RelayAllowListsTest {

    @Test
    void eachListenerKeepsItsOwnNetworks() throws Exception {
        InetAddress listedOnDns = InetAddress.getByName("203.0.113.10");
        InetAddress listedOnDoh = InetAddress.getByName("198.51.100.10");
        DnsAllow dns = new DnsAllow();
        dns.setCidr("203.0.113.0/24");
        DohAllow doh = new DohAllow();
        doh.setCidr("198.51.100.0/24");
        DnsRelaySnapshot snapshot = DnsRelayCatalog.build(List.of(), List.of(dns), List.of(doh), List.of(), List.of(),
                List.of(), List.of(), new AppSettings());

        assertThat(snapshot.allows("UDP", listedOnDns)).isTrue();
        assertThat(snapshot.allows("TCP", listedOnDns)).isTrue();
        assertThat(snapshot.allows("DoH", listedOnDns)).isFalse();
        assertThat(snapshot.allows("DoH", listedOnDoh)).isTrue();
        assertThat(snapshot.allows("DoT", listedOnDns)).isTrue();
        assertThat(snapshot.allows("DoQ", listedOnDoh)).isTrue();
        assertThat(snapshot.allows("DoH3", listedOnDns)).isTrue();
        assertThat(snapshot.allows("UNKNOWN", listedOnDns)).isFalse();
    }
}
