package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.core.type.filter.TypeFilter;

import java.util.Set;
import java.util.TreeSet;

/**
 * AOT-only discovery. No bean definitions are added to the application context.
 */
final class NativeHintScanner {
    private final ClassLoader loader;

    NativeHintScanner(ClassLoader loader) {
        this.loader = loader != null ? loader : NativeHintScanner.class.getClassLoader();
    }

    Set<String> findInterfaces(String root, TypeFilter filter) {
        return scan(Set.of(root), true, filter);
    }

    Set<String> findImplementations(String root, Class<?> base) {
        return scan(Set.of(root), false, new AssignableTypeFilter(base));
    }

    Set<String> findPlatformTypes(Set<String> roots, boolean interfaces, Class<?>... bases) {
        TypeFilter[] filters = new TypeFilter[bases.length];
        for (int i = 0; i < bases.length; i++) {
            filters[i] = new AssignableTypeFilter(bases[i]);
        }
        Set<String> types = scan(roots, interfaces, filters);
        for (Class<?> base : bases) {
            types.remove(base.getName());
        }
        return types;
    }

    private Set<String> scan(Set<String> roots, boolean interfaces, TypeFilter... filters) {
        var scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                var metadata = definition.getMetadata();
                return metadata.isIndependent() && (interfaces ? metadata.isInterface() : metadata.isConcrete());
            }
        };
        scanner.setResourceLoader(new DefaultResourceLoader(loader));
        for (TypeFilter filter : filters) {
            scanner.addIncludeFilter(filter);
        }
        Set<String> names = new TreeSet<>();
        for (String root : roots) {
            scanner.findCandidateComponents(root).forEach(candidate -> names.add(candidate.getBeanClassName()));
        }
        return names;
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class NativeHintScanner {
    private NativeHintScanner() {
    }
}
#endif

