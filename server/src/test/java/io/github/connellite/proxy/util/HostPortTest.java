package io.github.connellite.proxy.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HostPortTest {

    @Test
    void parsesHostPortAndBracketedIpv6() {
        HostPort v4 = HostPort.parse("1.1.1.1:53", 53);
        assertThat(v4.host()).isEqualTo("1.1.1.1");
        assertThat(v4.port()).isEqualTo(53);

        HostPort plain = HostPort.parse("dns.example", 53);
        assertThat(plain.host()).isEqualTo("dns.example");
        assertThat(plain.port()).isEqualTo(53);

        HostPort v6 = HostPort.parse("[2001:db8::1]:5353", 53);
        assertThat(v6.host()).isEqualTo("2001:db8::1");
        assertThat(v6.port()).isEqualTo(5353);

        assertThatThrownBy(() -> HostPort.parse("2001:db8::1", 53))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> HostPort.parse("dns.example:0", 53))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
