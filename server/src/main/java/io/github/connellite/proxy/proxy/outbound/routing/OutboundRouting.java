package io.github.connellite.proxy.proxy.outbound.routing;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.socket.nio.NioSocketChannel;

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
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.DatagramChannel;
import java.util.function.Supplier;

/** Reads the configured adapter on each connect. An unavailable adapter fails the connection. */
public final class OutboundRouting {

    private final Supplier<String> configuredName;

    public OutboundRouting(Supplier<String> configuredName) {
        this.configuredName = configuredName;
    }

    private String interfaceName() {
        String name = configuredName.get();
        return name == null ? "" : name.trim();
    }

    public boolean active() {
        return !interfaceName().isEmpty();
    }

    public Bootstrap tcp(EventLoopGroup group) {
        return new Bootstrap().group(group).channelFactory(RoutedNioSocketChannel::new);
    }

    public ChannelHandler pinHandler() {
        return new OutboundPinHandler(this);
    }

    final class RoutedNioSocketChannel extends NioSocketChannel {
        @Override
        protected boolean doConnect(SocketAddress remoteAddress, SocketAddress localAddress) throws Exception {
            pin(this, remoteAddress);
            return super.doConnect(remoteAddress, localAddress);
        }
    }

    public void pin(Channel channel, SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return;
        }
        OutboundPin.apply(channel, selected.name, selected.index, OutboundAddresses.ipv6(remote));
    }

    public void pin(AsynchronousSocketChannel channel, SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return;
        }
        OutboundPin.apply(channel, selected.name, selected.index, OutboundAddresses.ipv6(remote));
    }

    public void pin(DatagramChannel channel, SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return;
        }
        OutboundPin.apply(channel, selected.name, selected.index, OutboundAddresses.ipv6(remote));
    }

    public void pin(Socket socket, SocketAddress remote) throws IOException {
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
    public InetAddress bindAddress(SocketAddress remote) throws IOException {
        Selected selected = selection(remote);
        if (selected == null) {
            return null;
        }
        boolean ipv6 = OutboundAddresses.ipv6(remote);
        InetAddress address = ipv6 ? selected.ipv6 : selected.ipv4;
        if (!ipv6 && address == null && remote instanceof InetSocketAddress inet && inet.getAddress() == null) {
            address = selected.ipv6;
        }
        if (address == null) {
            throw new IOException("Outbound interface " + selected.name + " has no "
                    + (ipv6 ? "IPv6" : "IPv4") + " address");
        }
        return address;
    }

    private Selected selection(SocketAddress remote) throws IOException {
        if (OutboundAddresses.loopback(remote)) {
            return null;
        }
        String name = interfaceName();
        if (name.isEmpty()) {
            return null;
        }
        return open(name);
    }

    public static Selected open(String name) throws IOException {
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

    public record Selected(String name, int index, InetAddress ipv4, InetAddress ipv6) {
        public void pin(DatagramChannel channel, SocketAddress remote) throws IOException {
            if (!OutboundAddresses.loopback(remote)) {
                OutboundPin.apply(channel, name, index, OutboundAddresses.ipv6(remote));
            }
        }
    }
}
