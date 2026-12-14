package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

/**
 * MapStruct generates {@code *Impl} classes at compile time; register them for native images.
 */
@Configuration
@ImportRuntimeHints(MapStructNativeConfiguration.Hints.class)
public class MapStructNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {

        private static final MemberCategory[] CATEGORIES = {
                MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.INVOKE_DECLARED_METHODS
        };

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            var scanner = new NativeHintScanner(classLoader);
            // MapStruct's @Mapper has CLASS retention. Match the project's mapper naming convention.
            var mappers = scanner.findInterfaces("io.github.connellite.proxy.mapper",
                    (reader, factory) -> reader.getClassMetadata().getClassName().endsWith("Mapper"));
            for (Class<?> mapper : mappers) {
                hints.reflection().registerType(mapper, CATEGORIES);
                String name = mapper.getName() + "Impl";
                try {
                    Class<?> impl = Class.forName(name, false, mapper.getClassLoader()).asSubclass(mapper);
                    hints.reflection().registerType(impl, CATEGORIES);
                } catch (ClassNotFoundException ex) {
                    throw new IllegalStateException("Missing generated MapStruct mapper " + name, ex);
                }
            }
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class MapStructNativeConfiguration {
    private MapStructNativeConfiguration() {
    }
}
#endif
