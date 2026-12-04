package io.github.connellite.proxy.site;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SiteHeadersTest {

    @Test
    void fillsTheConnectionValues() {
        assertThat(SiteHeaders.expand("$remote_addr", "203.0.113.9", "app.example.com")).isEqualTo("203.0.113.9");
        assertThat(SiteHeaders.expand("$scheme://$host/", "203.0.113.9", "app.example.com"))
                .isEqualTo("https://app.example.com/");
        assertThat(SiteHeaders.expand("8443", "203.0.113.9", "app.example.com")).isEqualTo("8443");
    }

    @Test
    void refusesHeadersTheProxySetsItself() {
        assertThatThrownBy(() -> SiteHeaders.validName("Host")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SiteHeaders.validName("transfer-encoding")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SiteHeaders.validName("X Bad")).isInstanceOf(IllegalArgumentException.class);
        assertThat(SiteHeaders.validName(" X-Forwarded-Port ")).isEqualTo("X-Forwarded-Port");
    }

    @Test
    void refusesLineBreaksInValues() {
        assertThatThrownBy(() -> SiteHeaders.validValue("a\r\nInjected: 1")).isInstanceOf(IllegalArgumentException.class);
    }
}
