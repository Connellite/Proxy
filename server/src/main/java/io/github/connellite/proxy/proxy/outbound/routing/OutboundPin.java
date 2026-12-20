package io.github.connellite.proxy.proxy.outbound.routing;

import com.sun.jna.Native;
import io.github.connellite.proxy.util.RuntimeEnvironment;
import io.github.connellite.proxy.util.jna.binding.LinuxLibC;
import io.netty.channel.Channel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.io.FileDescriptor;
import java.io.IOException;
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Field;
import java.lang.reflect.InaccessibleObjectException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.net.Socket;
import java.net.SocketImpl;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.DatagramChannel;
import java.nio.charset.StandardCharsets;

/**
 * Pins one socket to a network interface. Windows uses {@code IP_UNICAST_IF}. Linux uses
 * {@code SO_BINDTODEVICE}, which needs {@code CAP_NET_RAW}.
 */
@Slf4j
@UtilityClass
class OutboundPin {

    /** {@code IPPROTO_IP} */
    private static final int IPPROTO_IP = 0;
    /** {@code IPPROTO_IPV6} */
    private static final int IPPROTO_IPV6 = 41;
    /** Windows {@code IP_UNICAST_IF} / {@code IPV6_UNICAST_IF}. */
    private static final int IP_UNICAST_IF = 31;
    /** Linux {@code SOL_SOCKET}. */
    private static final int SOL_SOCKET = 1;
    /** Linux {@code SO_BINDTODEVICE}. */
    private static final int SO_BINDTODEVICE = 25;

    public static void apply(FileDescriptor fd, String interfaceName, int index, boolean ipv6) throws IOException {
        if (RuntimeEnvironment.isWindows()) {
            applyWindows(fd, index, ipv6);
            return;
        }
        if (RuntimeEnvironment.isLinux()) {
            applyLinux(fd, interfaceName);
            return;
        }
        throw new IOException("Outbound interface is not supported on this operating system");
    }

    public static void apply(Channel channel, String interfaceName, int index, boolean ipv6) throws IOException {
        if (!(channel instanceof NioSocketChannel) && !(channel instanceof NioDatagramChannel)) {
            throw new IOException("Outbound interface is not supported for " + channel.getClass().getName());
        }
        apply(fileDescriptor(javaChannel(channel)), interfaceName, index, ipv6);
    }

    public static void apply(AsynchronousSocketChannel channel, String interfaceName, int index, boolean ipv6)
            throws IOException {
        apply(fileDescriptor(channel), interfaceName, index, ipv6);
    }

    public static void apply(DatagramChannel channel, String interfaceName, int index, boolean ipv6) throws IOException {
        apply(fileDescriptor(channel), interfaceName, index, ipv6);
    }

    /** The descriptor after {@link Socket#bind}, which is what creates it. */
    public static void apply(Socket socket, String interfaceName, int index, boolean ipv6) throws IOException {
        apply(socketDescriptor(socket), interfaceName, index, ipv6);
    }

    static <T extends AccessibleObject & Member> void makeAccessible(T member) {
        try {
            member.setAccessible(true);
        } catch (InaccessibleObjectException ex) {
            Class<?> owner = member.getDeclaringClass();
            log.error("Outbound socket access denied. Add --add-opens={}/{}=ALL-UNNAMED to the JVM options. {}",
                    owner.getModule().getName(), owner.getPackageName(), ex.toString());
            throw ex;
        }
    }

    private static void applyWindows(FileDescriptor fd, int index, boolean ipv6) throws IOException {
        if (ipv6) {
            setIntOption(fd, true, IPPROTO_IPV6, IP_UNICAST_IF, index);
            try {
                setIntOption(fd, false, IPPROTO_IP, IP_UNICAST_IF, OutboundAddresses.ipv4InterfaceIndex(index));
            } catch (IOException ignored) {
                // An IPv6-only socket rejects the IPv4 option.
            }
            return;
        }
        setIntOption(fd, false, IPPROTO_IP, IP_UNICAST_IF, OutboundAddresses.ipv4InterfaceIndex(index));
        try {
            setIntOption(fd, true, IPPROTO_IPV6, IP_UNICAST_IF, index);
        } catch (IOException ignored) {
            // An IPv4-only socket rejects the IPv6 option.
        }
    }

    private static void applyLinux(FileDescriptor fd, String interfaceName) throws IOException {
        int nativeFd = unixFd(fd);
        byte[] name = (interfaceName + "\0").getBytes(StandardCharsets.UTF_8);
        int result = LinuxLibC.instance().setsockopt(nativeFd, SOL_SOCKET, SO_BINDTODEVICE, name, name.length);
        if (result != 0) {
            throw new IOException("SO_BINDTODEVICE failed for " + interfaceName
                    + ", errno " + Native.getLastError() + " (CAP_NET_RAW is required)");
        }
    }

    /**
     * Same {@code sun.nio.ch.Net.setIntOption0} call as {@link OutboundIpTtl}. The IPv4 value is already
     * in network byte order; the last argument matches the TTL call and is not a second byte swap.
     */
    private static void setIntOption(FileDescriptor fd, boolean ipv6, int level, int option, int value)
            throws IOException {
        try {
            Class<?> net = Class.forName("sun.nio.ch.Net");
            Method setInt = net.getDeclaredMethod(
                    "setIntOption0",
                    FileDescriptor.class,
                    boolean.class,
                    int.class,
                    int.class,
                    int.class,
                    boolean.class);
            makeAccessible(setInt);
            setInt.invoke(null, fd, ipv6, level, option, value, true);
        } catch (Throwable ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            if (cause instanceof IOException io) {
                throw io;
            }
            throw new IOException("Cannot set the outbound interface: " + cause, cause);
        }
    }

    static Object javaChannel(Channel channel) throws IOException {
        try {
            // Use the declaring types registered in OutboundIpTtlNativeConfiguration.
            Class<?> type = channel instanceof NioSocketChannel ? NioSocketChannel.class : NioDatagramChannel.class;
            Method method = type.getDeclaredMethod("javaChannel");
            makeAccessible(method);
            return method.invoke(channel);
        } catch (ReflectiveOperationException ex) {
            throw new IOException("Cannot read the socket of " + channel.getClass().getName(), ex);
        }
    }

    private static FileDescriptor fileDescriptor(Object javaChannel) throws IOException {
        Class<?> type = javaChannel.getClass();
        while (type != null) {
            try {
                Method getFd = type.getDeclaredMethod("getFD");
                makeAccessible(getFd);
                return (FileDescriptor) getFd.invoke(javaChannel);
            } catch (NoSuchMethodException ignored) {
                type = type.getSuperclass();
            } catch (ReflectiveOperationException ex) {
                throw new IOException("Cannot read the socket descriptor", ex);
            }
        }
        return declaredDescriptor(javaChannel);
    }

    private static FileDescriptor declaredDescriptor(Object channel) throws IOException {
        Class<?> type = channel.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField("fd");
                makeAccessible(field);
                Object value = field.get(channel);
                if (value instanceof FileDescriptor descriptor) {
                    return descriptor;
                }
            } catch (NoSuchFieldException ignored) {
                // Keep walking. Asynchronous channels hide the descriptor on a superclass.
            } catch (IllegalAccessException ex) {
                throw new IOException("Cannot read the socket descriptor", ex);
            }
            type = type.getSuperclass();
        }
        throw new IOException("Socket descriptor was not found on " + channel.getClass().getName());
    }

    private static FileDescriptor socketDescriptor(Socket socket) throws IOException {
        try {
            Method getImpl = Socket.class.getDeclaredMethod("getImpl");
            makeAccessible(getImpl);
            SocketImpl impl = (SocketImpl) getImpl.invoke(socket);
            return declaredDescriptor(impl);
        } catch (ReflectiveOperationException ex) {
            throw new IOException("Cannot read the socket descriptor", ex);
        }
    }

    private static int unixFd(FileDescriptor descriptor) throws IOException {
        try {
            Field field = FileDescriptor.class.getDeclaredField("fd");
            makeAccessible(field);
            return field.getInt(descriptor);
        } catch (ReflectiveOperationException ex) {
            throw new IOException("Cannot read the numeric socket descriptor", ex);
        }
    }
}
