package io.github.connellite.proxy.proxy.outbound.routing;

import lombok.experimental.UtilityClass;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;

/**
 * Decisions that do not touch a socket: which destinations skip the pin, and the IPv4 option value.
 */
@UtilityClass
class OutboundAddresses {

    /**
     * Windows {@code IP_UNICAST_IF} takes the interface index in network byte order.
     * {@code IPV6_UNICAST_IF} takes the same index in host byte order.
     */
    public static int ipv4InterfaceIndex(int index) {
        return Integer.reverseBytes(index);
    }

    public static boolean loopback(SocketAddress address) {
        if (!(address instanceof InetSocketAddress inet)) {
            return false;
        }
        InetAddress resolved = inet.getAddress();
        if (resolved != null) {
            return resolved.isLoopbackAddress();
        }
        return loopbackName(inet.getHostString());
    }

    public static boolean ipv6(SocketAddress address) {
        return address instanceof InetSocketAddress inet
                && inet.getAddress() instanceof Inet6Address;
    }

    private static boolean loopbackName(String host) {
        if (host == null) {
            return false;
        }
        String name = host.trim();
        return "localhost".equalsIgnoreCase(name)
                || "127.0.0.1".equals(name)
                || "::1".equals(name)
                || "0:0:0:0:0:0:0:1".equals(name);
    }
}
