package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3
import com.sun.jna.Callback;
import com.sun.jna.Function;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.linux.LibC;
import com.sun.jna.platform.win32.Advapi32;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Psapi;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.hardware.VirtualMemory;
import oshi.software.os.OSFileStore;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

/**
 * OSHI talks to the OS through JNA. A native image cannot extract {@code jnidispatch}
 * or build JNA proxies unless those classes and the bundled library are registered up front.
 */
@Configuration
@ImportRuntimeHints(OshiNativeConfiguration.Hints.class)
public class OshiNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            MemberCategory[] categories = {
                    MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
                    MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                    MemberCategory.INVOKE_PUBLIC_METHODS,
                    MemberCategory.INVOKE_DECLARED_METHODS,
                    MemberCategory.DECLARED_FIELDS,
                    MemberCategory.PUBLIC_FIELDS
            };
            Class<?>[] types = {
                    SystemInfo.class,
                    CentralProcessor.class,
                    GlobalMemory.class,
                    VirtualMemory.class,
                    OperatingSystem.class,
                    OSProcess.class,
                    OSFileStore.class,
                    Native.class,
                    Pointer.class,
                    Structure.class,
                    Library.class,
                    Callback.class,
                    Function.class,
                    Kernel32.class,
                    Psapi.class,
                    Advapi32.class,
                    LibC.class
            };
            for (Class<?> type : types) {
                hints.reflection().registerType(type, categories);
                hints.jni().registerType(type, categories);
            }
            hints.proxies().registerJdkProxy(Kernel32.class);
            hints.proxies().registerJdkProxy(Psapi.class);
            hints.proxies().registerJdkProxy(Advapi32.class);
            hints.proxies().registerJdkProxy(LibC.class);
            hints.resources().registerPattern("com/sun/jna/**/*jnidispatch*");
            hints.resources().registerPattern("com/sun/jna/**");
            hints.resources().registerPattern("oshi.properties");
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class OshiNativeConfiguration {
    private OshiNativeConfiguration() {
    }
}
#endif
