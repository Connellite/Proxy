package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.core.type.filter.TypeFilter;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * AOT-only discovery. No bean definitions are added to the application context.
 */
@Slf4j
final class NativeHintScanner {
    private final ClassLoader loader;

    NativeHintScanner(ClassLoader loader) {
        this.loader = loader != null ? loader : NativeHintScanner.class.getClassLoader();
    }

    Set<Class<?>> findInterfaces(String root, TypeFilter filter) {
        return scan(Set.of(root), true, false, filter);
    }

    Set<Class<?>> findImplementations(String root, Class<?> base) {
        return scan(Set.of(root), false, false, new AssignableTypeFilter(base));
    }

    Set<Class<?>> findPlatformTypes(Set<String> roots, boolean interfaces, Class<?>... bases) {
        TypeFilter[] filters = new TypeFilter[bases.length];
        for (int i = 0; i < bases.length; i++) {
            filters[i] = new AssignableTypeFilter(bases[i]);
        }
        Set<Class<?>> types = scan(roots, interfaces, true, filters);
        types.removeAll(Set.of(bases));
        return types;
    }

    private Set<Class<?>> scan(Set<String> roots, boolean interfaces, boolean optional, TypeFilter... filters) {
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
        Set<Class<?>> types = new LinkedHashSet<>();
        for (String name : names) {
            try {
                types.add(Class.forName(name, false, loader));
            } catch (ClassNotFoundException | LinkageError ex) {
                if (!optional) {
                    throw new IllegalStateException("Cannot load AOT candidate " + name, ex);
                }
                log.debug("Skipping unavailable platform type {}", name, ex);
            }
        }
        return types;
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class NativeHintScanner {
    private NativeHintScanner() {
    }
}
#endif

