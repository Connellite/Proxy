package io.github.connellite.proxy.proxy.outbound.settings;

import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;

import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/**
 * Adapters the outbound-interface list can offer. Loopback is omitted; a saved name stays selectable.
 */
@UtilityClass
public class OutboundInterfaces {

    public static void fill(OutboundSettingsGWTDTO dto) {
        List<String> names = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface nic = interfaces.nextElement();
                if (!nic.isUp() || nic.isLoopback()) {
                    continue;
                }
                String name = nic.getName();
                if (name == null || name.isEmpty()) {
                    continue;
                }
                names.add(name);
                labels.add(label(nic, name));
            }
        } catch (SocketException ignored) {
            // The saved name is still offered below.
        }
        String selected = StringUtils.trimToEmpty(dto.getOutboundInterface());
        if (!selected.isEmpty() && !names.contains(selected)) {
            names.add(selected);
            labels.add(selected);
        }
        dto.setInterfaceNames(names);
        dto.setInterfaceLabels(labels);
    }

    private static String label(NetworkInterface nic, String name) {
        String display = nic.getDisplayName();
        if (display == null || display.isEmpty() || display.equals(name)) {
            return name;
        }
        return display + " (" + name + ")";
    }
}
