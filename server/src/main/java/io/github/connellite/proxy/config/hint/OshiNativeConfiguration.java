package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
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
 * OSHI types for a native image. JNA itself is registered by {@link JnaNativeConfiguration}.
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
                    MemberCategory.ACCESS_DECLARED_FIELDS,
                    MemberCategory.ACCESS_PUBLIC_FIELDS
            };
            Class<?>[] types = {
                    SystemInfo.class,
                    CentralProcessor.class,
                    GlobalMemory.class,
                    VirtualMemory.class,
                    OperatingSystem.class,
                    OSProcess.class,
                    OSFileStore.class
            };
            for (Class<?> type : types) {
                hints.reflection().registerType(type, categories);
                hints.jni().registerType(type, categories);
            }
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
