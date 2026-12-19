package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3

import io.netty.channel.nio.AbstractNioChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.springframework.aot.hint.ExecutableMode;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

import java.io.FileDescriptor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.Socket;

/**
 * GraalVM reflection/JNI metadata for {@link io.github.connellite.proxy.proxy.outbound.routing.OutboundIpTtl}.
 * Without these hints, {@code Class.getDeclaredMethod("javaChannel")} fails at runtime in native
 * images with {@link NoSuchMethodException} even though the method exists on the JVM.
 */
@Configuration
@ImportRuntimeHints(OutboundIpTtlNativeConfiguration.Hints.class)
public class OutboundIpTtlNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            registerJavaChannel(hints, NioSocketChannel.class);
            registerJavaChannel(hints, NioDatagramChannel.class);
            registerJavaChannel(hints, AbstractNioChannel.class);

            registerGetFd(hints, classLoader, "sun.nio.ch.SocketChannelImpl");
            registerGetFd(hints, classLoader, "sun.nio.ch.DatagramChannelImpl");
            registerGetFd(hints, classLoader, "sun.nio.ch.NioSocketImpl");
            registerSetIntOption0(hints, classLoader);
            registerDescriptorField(hints, classLoader, "sun.nio.ch.WindowsAsynchronousSocketChannelImpl");
            registerDescriptorField(hints, classLoader, "sun.nio.ch.UnixAsynchronousSocketChannelImpl");
            registerDescriptorField(hints, classLoader, "sun.nio.ch.AsynchronousSocketChannelImpl");
            registerDescriptorField(hints, classLoader, "sun.nio.ch.NioSocketImpl");
            registerDeclaredField(hints, FileDescriptor.class, "fd");
            registerDeclaredField(hints, FileDescriptor.class, "handle");
            registerDeclaredMethod(hints, Socket.class, "getImpl");
            registerDeclaredField(hints, classLoader,
                    "org.apache.sshd.common.io.nio2.Nio2ServiceFactory", "group");
            registerDeclaredField(hints, classLoader,
                    "org.apache.sshd.common.io.nio2.Nio2ServiceFactory", "resuming");
        }

        private static void registerJavaChannel(RuntimeHints hints, Class<?> type) {
            Method method = findDeclaredMethod(type, "javaChannel");
            if (method != null) {
                hints.reflection().registerMethod(method, ExecutableMode.INVOKE);
            }
        }

        private static void registerGetFd(RuntimeHints hints, ClassLoader classLoader, String className) {
            try {
                Class<?> type = Class.forName(className, false, classLoader);
                Method getFd = findDeclaredMethod(type, "getFD");
                if (getFd != null) {
                    hints.reflection().registerMethod(getFd, ExecutableMode.INVOKE);
                }
            } catch (ClassNotFoundException ignored) {
                // JDK / platform variant without this channel impl
            }
        }

        private static void registerDescriptorField(RuntimeHints hints, ClassLoader classLoader, String className) {
            registerDeclaredField(hints, classLoader, className, "fd");
        }

        private static void registerDeclaredField(RuntimeHints hints, Class<?> type, String name) {
            try {
                Field field = type.getDeclaredField(name);
                hints.reflection().registerField(field);
            } catch (NoSuchFieldException ignored) {
                // The field exists only on one JDK or OS.
            }
        }

        private static void registerDeclaredField(RuntimeHints hints, ClassLoader classLoader, String className,
                                                  String name) {
            try {
                Class<?> type = Class.forName(className, false, classLoader);
                registerDeclaredField(hints, type, name);
            } catch (ClassNotFoundException ignored) {
                // Optional JDK or SSHD type.
            }
        }

        private static void registerDeclaredMethod(RuntimeHints hints, Class<?> type, String name) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals(name)) {
                    hints.reflection().registerMethod(method, ExecutableMode.INVOKE);
                }
            }
        }

        private static void registerSetIntOption0(RuntimeHints hints, ClassLoader classLoader) {
            try {
                Class<?> net = Class.forName("sun.nio.ch.Net", false, classLoader);
                Method setInt = net.getDeclaredMethod(
                        "setIntOption0",
                        FileDescriptor.class,
                        boolean.class,
                        int.class,
                        int.class,
                        int.class,
                        boolean.class);
                hints.reflection().registerMethod(setInt, ExecutableMode.INVOKE);
                // Native method — Graal needs an explicit JNI hint as well as reflection.
                hints.jni().registerMethod(setInt, ExecutableMode.INVOKE);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("sun.nio.ch.Net.setIntOption0 missing", ex);
            }
        }

        private static Method findDeclaredMethod(Class<?> type, String name, Class<?>... parameterTypes) {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                try {
                    return current.getDeclaredMethod(name, parameterTypes);
                } catch (NoSuchMethodException ignored) {
                    // keep walking
                }
            }
            return null;
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class OutboundIpTtlNativeConfiguration {
    private OutboundIpTtlNativeConfiguration() {
    }
}
#endif
