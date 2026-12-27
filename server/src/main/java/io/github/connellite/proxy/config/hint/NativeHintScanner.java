package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.ClassMetadata;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.core.type.filter.TypeFilter;
import org.springframework.util.ResourceUtils;

import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URL;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * AOT-only discovery. No bean definitions are added to the application context.
 */
final class NativeHintScanner {
    private final ClassLoader loader;

    NativeHintScanner(ClassLoader loader) {
        this.loader = loader != null ? loader : NativeHintScanner.class.getClassLoader();
    }

    Set<String> findAllTypes(String root) {
        return scan(Set.of(root), metadata -> !metadata.getClassName().endsWith(".package-info"),
                (reader, factory) -> true);
    }

    /** Match the named top-level types and their nested classes, including SPI implementations. */
    Set<String> findTypeFamilies(String root, String... relativeNames) {
        Set<String> families = Set.of(relativeNames);
        return scan(Set.of(root), metadata -> {
            String name = metadata.getClassName().substring(root.length() + 1);
            int nested = name.indexOf('$');
            return families.contains(nested < 0 ? name : name.substring(0, nested));
        }, (reader, factory) -> true);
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
        return scan(roots, metadata -> metadata.isIndependent()
                && (interfaces ? metadata.isInterface() : metadata.isConcrete()), filters);
    }

    private Set<String> scan(Set<String> roots, Predicate<ClassMetadata> candidate, TypeFilter... filters) {
        var scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return candidate.test(definition.getMetadata());
            }
        };
        scanner.setResourceLoader(new MultiReleaseResourceResolver(loader));
        for (TypeFilter filter : filters) {
            scanner.addIncludeFilter(filter);
        }
        Set<String> names = new TreeSet<>();
        for (String root : roots) {
            scanner.findCandidateComponents(root).forEach(component -> names.add(component.getBeanClassName()));
        }
        return names;
    }

    private static final class MultiReleaseResourceResolver extends PathMatchingResourcePatternResolver {
        MultiReleaseResourceResolver(ClassLoader loader) {
            super(loader);
        }

        @Override
        protected Set<Resource> doFindPathMatchingJarResources(Resource resource, URL url, String pattern)
                throws IOException {
            if (url.openConnection() instanceof JarURLConnection connection
                    && ResourceUtils.isFileURL(connection.getJarFileURL())) {
                var file = ResourceUtils.getFile(connection.getJarFileURL());
                try (var jar = new JarFile(file, false, JarFile.OPEN_READ, JarFile.runtimeVersion())) {
                    if (jar.isMultiRelease()) {
                        // The package URL may point into META-INF/versions/N, hiding base-only classes.
                        // Enumerate logical names and let the class loader resolve the effective bytecode.
                        String entry = connection.getEntryName();
                        String root = entry == null ? "" : entry.replaceFirst("^META-INF/versions/[0-9]+/", "");
                        Set<Resource> matches = new LinkedHashSet<>();
                        jar.versionedStream().map(JarEntry::getName)
                                .filter(name -> name.startsWith(root))
                                .filter(name -> getPathMatcher().match(pattern, name.substring(root.length())))
                                .forEach(name -> matches.add(new ClassPathResource(name, getClassLoader())));
                        return matches;
                    }
                }
            }
            return super.doFindPathMatchingJarResources(resource, url, pattern);
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class NativeHintScanner {
    private NativeHintScanner() {
    }
}
#endif

