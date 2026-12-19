package io.github.connellite.proxy.proxy.outbound.settings;

import com.google.common.net.InetAddresses;
import io.github.connellite.proxy.dto.AppSettings;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;

/**
 * Normalizes the outbound-interface settings before they are stored.
 */
@UtilityClass
public class OutboundInterfaceSettings {

    public static final String DEFAULT_DNS_SERVER = "1.1.1.1";

    public static void normalize(AppSettings settings) {
        String nic = StringUtils.trimToEmpty(settings.getOutboundInterface());
        settings.setOutboundInterface(nic);
        String dns = StringUtils.trimToEmpty(settings.getOutboundInterfaceDnsServer());
        if (dns.isEmpty()) {
            dns = DEFAULT_DNS_SERVER;
        }
        if (!InetAddresses.isInetAddress(dns)) {
            throw new IllegalArgumentException("Outbound DNS server must be an IP address");
        }
        if (settings.isOutboundInterfaceDns() && nic.isEmpty()) {
            throw new IllegalArgumentException("Outbound DNS requires a network interface");
        }
        settings.setOutboundInterfaceDnsServer(dns);
    }
}
