package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;

import java.io.IOException;
import java.util.Arrays;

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
            var metadata = new SimpleMetadataReaderFactory(classLoader);
            for (String mapper : mappers) {
                String impl = mapper + "Impl";
                try {
                    var type = metadata.getMetadataReader(impl).getClassMetadata();
                    if (!type.isConcrete() || !Arrays.asList(type.getInterfaceNames()).contains(mapper)) {
                        throw new IllegalStateException(impl + " must implement " + mapper);
                    }
                } catch (IOException ex) {
                    throw new IllegalStateException("Cannot read generated MapStruct mapper " + impl, ex);
                }
                hints.reflection().registerType(TypeReference.of(mapper), CATEGORIES);
                hints.reflection().registerType(TypeReference.of(impl), CATEGORIES);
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
