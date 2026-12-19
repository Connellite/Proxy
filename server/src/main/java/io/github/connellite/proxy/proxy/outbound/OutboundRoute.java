package io.github.connellite.proxy.proxy.outbound;

import com.google.common.net.InetAddresses;
import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.service.SettingsService;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.EventLoopGroup;
import io.netty.resolver.AddressResolverGroup;
import org.springframework.stereotype.Component;
import org.xbill.DNS.Type;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.DatagramChannel;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Selected outbound interface, read on each connect. An empty setting leaves the OS route alone.
 * A missing adapter or a failed pin fails the connect instead of falling back into a VPN route.
 */
@Component
public class OutboundRoute {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);
    private static volatile OutboundRoute current;

    private final SettingsService settingsService;
    private final ProxyProperties properties;
    private final ConcurrentHashMap<String, CachedAddress> cache = new ConcurrentHashMap<>();

    public OutboundRoute(SettingsService settingsService, ProxyProperties properties) {
        this.settingsService = settingsService;
        this.properties = properties;
        current = this;
    }

    /** Client TCP bootstrap. The DNS resolver is installed only while the DNS option is on. */
    public static Bootstrap tcp(EventLoopGroup group) {
        Bootstrap bootstrap = new Bootstrap()
                .group(group)
                .channelFactory(RoutedNioSocketChannel::new);
        if (dnsOn()) {
            bootstrap.resolver(resolverGroup());
        }
        return bootstrap;
    }

    private static AddressResolverGroup<InetSocketAddress> resolverGroup() {
        return PinnedDnsResolverGroup.INSTANCE;
    }

    public static boolean active() {
        return !interfaceName().isEmpty();
    }

    public static boolean dnsOn() {
        OutboundRoute route = current;
        if (route == null) {
            return false;
        }
        AppSettings settings = route.settings();
        return settings.isOutboundInterfaceDns() && !blank(settings.getOutboundInterface());
    }

    public static InetSocketAddress resolveNow(String host, int port) throws IOException {
        if (InetAddresses.isInetAddress(host)) {
            return new InetSocketAddress(InetAddresses.forString(host), port);
        }
        OutboundRoute route = current;
        if (route == null || !dnsOn()) {
            return new InetSocketAddress(InetAddress.getByName(host), port);
        }
        return new InetSocketAddress(route.lookup(host), port);
    }

    /** Replaces an unresolved address when the DNS option is on. Resolved addresses pass through. */
    public static SocketAddress rewrite(SocketAddress address) throws IOException {
        if (!(address instanceof InetSocketAddress inet) || !inet.isUnresolved() || !dnsOn()) {
            return address;
        }
        return resolveNow(inet.getHostString(), inet.getPort());
    }

    public static void pin(Channel channel, SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return;
        }
        OutboundPin.apply(channel, selected.name, selected.index, OutboundAddresses.ipv6(remote));
    }

    public static void pin(AsynchronousSocketChannel channel, SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return;
        }
        OutboundPin.apply(channel, selected.name, selected.index, OutboundAddresses.ipv6(remote));
    }

    public static void pin(DatagramChannel channel, SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return;
        }
        OutboundPin.apply(channel, selected.name, selected.index, OutboundAddresses.ipv6(remote));
    }

    public static void pin(Socket socket, SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return;
        }
        OutboundPin.apply(socket, selected.name, selected.index, OutboundAddresses.ipv6(remote));
    }

    /**
     * Address to bind before connect, or {@code null} when the socket should stay unbound
     * (option off, or the destination is loopback).
     */
    public static InetAddress bindAddress(SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return null;
        }
        boolean ipv6 = OutboundAddresses.ipv6(remote);
        InetAddress address = ipv6 ? selected.ipv6 : selected.ipv4;
        if (!ipv6 && address == null && remote instanceof InetSocketAddress inet && inet.getAddress() == null) {
            address = selected.ipv4 != null ? selected.ipv4 : selected.ipv6;
        }
        if (address == null) {
            throw new IOException("Outbound interface " + selected.name + " has no "
                    + (ipv6 ? "IPv6" : "IPv4") + " address");
        }
        return address;
    }

    private InetAddress lookup(String host) throws IOException {
        Selected selected = requireSelected();
        AppSettings settings = settings();
        String server = settings.getOutboundInterfaceDnsServer();
        String key = selected.name + "|" + server + "|" + host.toLowerCase();
        long now = System.nanoTime();
        CachedAddress cached = cache.get(key);
        if (cached != null && cached.expiresAtNanos > now) {
            return cached.address;
        }
        if (cache.size() > 256) {
            cache.clear();
        }
        InetAddress serverAddress = InetAddresses.forString(server);
        InetAddress address = query(host, selected, serverAddress);
        cache.put(key, new CachedAddress(address, now + CACHE_TTL.toNanos()));
        return address;
    }

    private InetAddress query(String host, Selected selected, InetAddress server) throws IOException {
        int timeoutMs = Math.max(1, properties.getConnectTimeoutMs());
        InetAddress found = null;
        if (selected.ipv4 != null) {
            found = PinnedDnsQuery.lookup(host, Type.A, server, timeoutMs, selected);
        }
        if (found == null && selected.ipv6 != null) {
            found = PinnedDnsQuery.lookup(host, Type.AAAA, server, timeoutMs, selected);
        }
        if (found == null) {
            throw new UnknownHostException(host);
        }
        return found;
    }

    private static Selected selection(SocketAddress remote) throws IOException {
        if (OutboundAddresses.loopback(remote)) {
            return null;
        }
        OutboundRoute route = current;
        if (route == null) {
            return null;
        }
        String name = interfaceName();
        if (name.isEmpty()) {
            return null;
        }
        return route.open(name);
    }

    private Selected requireSelected() throws IOException {
        String name = interfaceName();
        if (name.isEmpty()) {
            throw new IOException("Outbound DNS requires a network interface");
        }
        return open(name);
    }

    private Selected open(String name) throws IOException {
        NetworkInterface nic;
        try {
            nic = NetworkInterface.getByName(name);
        } catch (SocketException ex) {
            throw new IOException("Outbound interface " + name + " is not available", ex);
        }
        if (nic == null || !nic.isUp()) {
            throw new IOException("Outbound interface " + name + " is not available");
        }
        InetAddress ipv4 = null;
        InetAddress ipv6 = null;
        for (InterfaceAddress address : nic.getInterfaceAddresses()) {
            InetAddress ip = address.getAddress();
            if (ip == null || ip.isLoopbackAddress() || ip.isLinkLocalAddress()) {
                continue;
            }
            if (ip instanceof Inet4Address && ipv4 == null) {
                ipv4 = ip;
            } else if (ip instanceof Inet6Address && ipv6 == null) {
                ipv6 = ip;
            }
        }
        return new Selected(name, nic.getIndex(), ipv4, ipv6);
    }

    private static String interfaceName() {
        OutboundRoute route = current;
        if (route == null) {
            return "";
        }
        return blank(route.settings().getOutboundInterface()) ? "" : route.settings().getOutboundInterface().trim();
    }

    private AppSettings settings() {
        return settingsService.get();
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    record Selected(String name, int index, InetAddress ipv4, InetAddress ipv6) {
    }

    private record CachedAddress(InetAddress address, long expiresAtNanos) {
    }
}
