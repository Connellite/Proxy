package io.github.connellite.proxy.proxy.outbound;

import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.proxy.outbound.dns.OutboundDnsResolver;
import io.github.connellite.proxy.proxy.outbound.routing.OutboundRouting;
import io.github.connellite.proxy.service.SettingsService;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.EventLoopGroup;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.DatagramChannel;

/**
 * Selected outbound interface, read on each connect. An empty setting leaves the OS route alone.
 * A missing adapter or a failed pin fails the connect instead of falling back into a VPN route.
 */
@Component
public class OutboundRoute {

    private static volatile OutboundRoute current;
    // A channel may be created before Spring starts. Read the adapter only when it connects.
    private static final OutboundRouting ROUTING = new OutboundRouting(() -> {
        OutboundRoute route = current;
        return route == null ? "" : route.settingsService.get().getOutboundInterface();
    });

    private final SettingsService settingsService;
    private final OutboundDnsResolver dns;

    public OutboundRoute(SettingsService settingsService, ProxyProperties properties) {
        this.settingsService = settingsService;
        dns = new OutboundDnsResolver(settingsService::get, properties::getConnectTimeoutMs);
        current = this;
    }

    public static Bootstrap tcp(EventLoopGroup group) {
        OutboundRoute route = current;
        Bootstrap bootstrap = ROUTING.tcp(group);
        if (route != null && route.dns.enabled()) {
            bootstrap.resolver(route.dns.resolverGroup());
        }
        return bootstrap;
    }

    public static boolean active() {
        return ROUTING.active();
    }

    public static boolean dnsOn() {
        OutboundRoute route = current;
        return route != null && route.dns.enabled();
    }

    public static InetSocketAddress resolveNow(String host, int port) throws IOException {
        OutboundRoute route = current;
        return route == null ? new InetSocketAddress(InetAddress.getByName(host), port)
                : route.dns.resolveNow(host, port);
    }

    /** Replaces an unresolved address when the DNS option is on. Resolved addresses pass through. */
    public static SocketAddress rewrite(SocketAddress address) throws IOException {
        if (!(address instanceof InetSocketAddress inet) || !inet.isUnresolved() || !dnsOn()) {
            return address;
        }
        return resolveNow(inet.getHostString(), inet.getPort());
    }

    public static void pin(Channel channel, SocketAddress remote) throws IOException {
        ROUTING.pin(channel, remote);
    }

    public static void pin(AsynchronousSocketChannel channel, SocketAddress remote) throws IOException {
        ROUTING.pin(channel, remote);
    }

    public static void pin(DatagramChannel channel, SocketAddress remote) throws IOException {
        ROUTING.pin(channel, remote);
    }

    public static void pin(Socket socket, SocketAddress remote) throws IOException {
        ROUTING.pin(socket, remote);
    }

    public static InetAddress bindAddress(SocketAddress remote) throws IOException {
        return ROUTING.bindAddress(remote);
    }

    public static ChannelHandler pinHandler() {
        return ROUTING.pinHandler();
    }
}
