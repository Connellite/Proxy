package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3
import com.sun.jna.Callback;
import com.sun.jna.CallbackReference;
import com.sun.jna.FromNativeConverter;
import com.sun.jna.Function;
import com.sun.jna.IntegerType;
import com.sun.jna.JNIEnv;
import com.sun.jna.PointerType;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.NativeMapped;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.ToNativeConverter;
import com.sun.jna.WString;
import com.sun.jna.platform.linux.LibC;
import com.sun.jna.platform.win32.Advapi32;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Psapi;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.ShortBuffer;

/**
 * JNA in a native image. {@code jnidispatch} calls {@code FindClass} during {@code JNI_OnLoad}
 * before any library query. Without these classes the image dies with
 * {@code JNA: Problems loading core IDs: java.lang.Class}.
 * <p>
 * Call {@link #register(RuntimeHints)} from another hint registrar that uses JNA.
 */
@Configuration
@ImportRuntimeHints(JnaNativeConfiguration.Hints.class)
public class JnaNativeConfiguration {

    private static final MemberCategory[] CATEGORIES = {
            MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
            MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
            MemberCategory.INVOKE_PUBLIC_METHODS,
            MemberCategory.INVOKE_DECLARED_METHODS,
            MemberCategory.DECLARED_FIELDS,
            MemberCategory.PUBLIC_FIELDS
    };

    public static void register(RuntimeHints hints) {
        register(hints, JnaNativeConfiguration.class.getClassLoader());
    }

    public static void register(RuntimeHints hints, ClassLoader classLoader) {
        Class<?>[] types = {
                Object.class,
                Class.class,
                Method.class,
                String.class,
                Void.class,
                Boolean.class,
                Byte.class,
                Character.class,
                Short.class,
                Integer.class,
                Long.class,
                Float.class,
                Double.class,
                Buffer.class,
                ByteBuffer.class,
                CharBuffer.class,
                ShortBuffer.class,
                IntBuffer.class,
                LongBuffer.class,
                FloatBuffer.class,
                DoubleBuffer.class,
                System.class,
                PrintStream.class,
                Native.class,
                Native.ffi_callback.class,
                Pointer.class,
                PointerType.class,
                Structure.class,
                Structure.ByValue.class,
                Callback.class,
                CallbackReference.class,
                WString.class,
                NativeMapped.class,
                IntegerType.class,
                JNIEnv.class,
                FromNativeConverter.class,
                ToNativeConverter.class,
                Function.class,
                Library.class,
                Guid.class,
                Guid.GUID.class,
                Kernel32.class,
                Psapi.class,
                Advapi32.class,
                LibC.class
        };
        for (Class<?> type : types) {
            hints.jni().registerType(type, CATEGORIES);
            hints.reflection().registerType(type, CATEGORIES);
        }
        // Package-private types jnidispatch looks up by name. They cannot be named as class literals.
        for (String typeName : new String[] {
                "com.sun.jna.Structure$FFIType",
                "com.sun.jna.Structure$FFIType$FFITypes",
                "com.sun.jna.CallbackReference$AttachOptions"
        }) {
            TypeReference type = TypeReference.of(typeName);
            hints.jni().registerType(type, CATEGORIES);
            hints.reflection().registerType(type, CATEGORIES);
        }
        hints.resources().registerPattern("com/sun/jna/**/*jnidispatch*");
        hints.resources().registerPattern("com/sun/jna/**");
        registerStructures(hints, classLoader);
        registerLibraryProxies(hints, classLoader);
    }

    /**
     * {@code Native.load} builds a JDK proxy of the library interface. The image must list each one;
     * otherwise the first missing library, such as {@code Ole32}, aborts the call.
     */
    private static void registerLibraryProxies(RuntimeHints hints, ClassLoader classLoader) {
        ClassLoader loader = classLoader != null ? classLoader : JnaNativeConfiguration.class.getClassLoader();
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition beanDefinition) {
                AnnotationMetadata metadata = beanDefinition.getMetadata();
                return metadata.isInterface() && metadata.isIndependent();
            }
        };
        scanner.setResourceLoader(new DefaultResourceLoader(loader));
        scanner.addIncludeFilter(new AssignableTypeFilter(Library.class));
        for (String root : new String[] {"com.sun.jna", "oshi.jna", "io.github.connellite.proxy.util.jna"}) {
            for (BeanDefinition candidate : scanner.findCandidateComponents(root)) {
                String name = candidate.getBeanClassName();
                if (name == null) {
                    continue;
                }
                try {
                    Class<?> type = Class.forName(name, false, loader);
                    if (!type.isInterface() || type == Library.class || !Library.class.isAssignableFrom(type)) {
                        continue;
                    }
                    hints.proxies().registerJdkProxy(type);
                    hints.reflection().registerType(type, CATEGORIES);
                } catch (Throwable ignored) {
                    // A platform library that cannot be loaded on this JDK is skipped.
                }
            }
        }
    }

    /**
     * JNA reads structure fields with {@code getDeclaredFields()} and creates nested values such as
     * {@code WinDef.DWORD} through a public no-arg constructor. A native image exposes neither unless
     * the class is registered, which fails field layout with an empty field list or
     * {@code NoSuchMethodException: WinDef$DWORD.<init>()}.
     */
    private static void registerStructures(RuntimeHints hints, ClassLoader classLoader) {
        ClassLoader loader = classLoader != null ? classLoader : JnaNativeConfiguration.class.getClassLoader();
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.setResourceLoader(new DefaultResourceLoader(loader));
        scanner.addIncludeFilter(new AssignableTypeFilter(Structure.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(IntegerType.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(PointerType.class));
        String[] roots = {"com.sun.jna", "oshi.jna", "oshi.driver", "oshi.software", "oshi.hardware",
                "io.github.connellite.proxy.util.jna"};
        for (String root : roots) {
            for (BeanDefinition candidate : scanner.findCandidateComponents(root)) {
                String name = candidate.getBeanClassName();
                if (name == null) {
                    continue;
                }
                try {
                    Class<?> type = Class.forName(name, false, loader);
                    if (!mappedType(type)) {
                        continue;
                    }
                    hints.reflection().registerType(type, CATEGORIES);
                    hints.jni().registerType(type, CATEGORIES);
                } catch (Throwable ignored) {
                    // A platform structure that cannot be loaded on this JDK is skipped.
                }
            }
        }
    }

    private static boolean mappedType(Class<?> type) {
        if (type == Structure.class || type == IntegerType.class || type == PointerType.class) {
            return false;
        }
        return Structure.class.isAssignableFrom(type)
                || IntegerType.class.isAssignableFrom(type)
                || PointerType.class.isAssignableFrom(type);
    }

    static final class Hints implements RuntimeHintsRegistrar {

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            register(hints, classLoader);
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class JnaNativeConfiguration {
    private JnaNativeConfiguration() {
    }
}
#endif
