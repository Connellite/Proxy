package io.github.connellite.proxy.proxy.outbound.settings;

import io.github.connellite.proxy.dto.AppSettings;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboundInterfaceSettingsTest {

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
