package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

/**
 * Caffeine looks up both the cache implementation and its node factory by name.
 * Both must be reachable in the native image.
 */
@Configuration
@ImportRuntimeHints(CaffeineNativeConfiguration.Hints.class)
public class CaffeineNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {
        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            var scanner = new NativeHintScanner(classLoader);
            for (String name : scanner.findAllTypes(Caffeine.class.getPackageName())) {
                hints.reflection().registerType(TypeReference.of(name),
                        MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                        MemberCategory.ACCESS_DECLARED_FIELDS,
                        MemberCategory.INVOKE_DECLARED_METHODS);
            }
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class CaffeineNativeConfiguration {
    private CaffeineNativeConfiguration() {
    }
}
#endif
