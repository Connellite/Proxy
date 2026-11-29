package io.github.connellite.proxy.dns.server;

import io.github.connellite.proxy.dns.RelaySnapshot;
import io.github.connellite.proxy.model.RelayRouteMode;
import org.junit.jupiter.api.Test;
import org.xbill.DNS.Type;

import java.net.InetAddress;

import static org.assertj.core.api.Assertions.assertThat;

class DnsAnswersTest {

    @Test
    void matchedNameHidesRecordsThatCarryTheRealAddress() throws Exception {
        InetAddress relay = InetAddress.getByName("203.0.113.10");
        RelaySnapshot.Route route = new RelaySnapshot.Route("ip.example.ru", RelayRouteMode.RELAY, "origin.example", null, null);
        assertThat(DnsAnswers.decide(route, Type.A, relay)).isEqualTo(DnsAnswers.ANSWER);
        assertThat(DnsAnswers.decide(route, Type.AAAA, relay)).isEqualTo(DnsAnswers.NODATA);
        assertThat(DnsAnswers.decide(route, Type.HTTPS, relay)).isEqualTo(DnsAnswers.NODATA);
        assertThat(DnsAnswers.decide(route, Type.SVCB, relay)).isEqualTo(DnsAnswers.NODATA);
        // Type.ANY is rejected in DnsServer.exchange before decide.
        assertThat(DnsAnswers.decide(route, Type.A, null)).isEqualTo(DnsAnswers.SERVFAIL);
        assertThat(DnsAnswers.decide(null, Type.A, relay)).isEqualTo(DnsAnswers.FORWARD);
    }
}
