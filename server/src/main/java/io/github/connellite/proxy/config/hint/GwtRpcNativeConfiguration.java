package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_3
import com.google.gwt.user.client.rpc.CustomFieldSerializer;
import com.google.gwt.user.client.rpc.IsSerializable;
import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.server.rpc.ServerCustomFieldSerializer;
import com.google.gwt.user.server.rpc.impl.SerializabilityUtil;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import org.springframework.aot.hint.ExecutableMode;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.util.ClassUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.Vector;

/**
 * GWT-RPC loads {@code *_CustomFieldSerializer} / {@code *_ServerCustomFieldSerializer}
 * via {@code Class.forName}. Without those classes registered, native images fall back to
 * reflecting into JDK collection fields and emit a payload the browser cannot deserialize.
 */
@Configuration
@ImportRuntimeHints(GwtRpcNativeConfiguration.Hints.class)
public class GwtRpcNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {

        private static final MemberCategory[] TYPE_CATEGORIES = {
                MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.DECLARED_FIELDS,
                MemberCategory.PUBLIC_FIELDS,
                MemberCategory.INTROSPECT_PUBLIC_METHODS,
                MemberCategory.INTROSPECT_DECLARED_METHODS
        };

        private static final String RPC_PACKAGE = AdminRpcException.class.getPackageName();

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            ClassLoader loader = classLoader != null ? classLoader : getClass().getClassLoader();
            NativeHintScanner scanner = new NativeHintScanner(loader);
            Set<String> endpoints = scanner.findInterfaces(RPC_PACKAGE, new AssignableTypeFilter(RemoteService.class));
            endpoints.add(GwtRemoteServiceServlet.class.getName());
            endpoints.addAll(scanner.findImplementations(GwtRemoteServiceServlet.class.getPackageName(), GwtRemoteServiceServlet.class));
            for (String name : endpoints) {
                Class<?> type = ClassUtils.resolveClassName(name, loader);
                hints.reflection().registerType(type, TYPE_CATEGORIES);
                registerRpcMethods(hints, type);
            }

            Set<Class<?>> models = new LinkedHashSet<>();
            for (String name : scanner.findImplementations(RPC_PACKAGE, IsSerializable.class)) {
                models.add(ClassUtils.resolveClassName(name, loader));
            }
            // Keep support for common RPC values even if the current client does not use them.
            models.addAll(List.of(ArrayList.class, LinkedList.class, Vector.class, HashMap.class,
                    LinkedHashMap.class, HashSet.class, String.class, Boolean.class, Integer.class,
                    Long.class, String[].class, Throwable.class, Exception.class, RuntimeException.class,
                    Collections.emptyList().getClass(), Collections.emptyMap().getClass(),
                    Collections.emptySet().getClass(), Collections.singletonList("").getClass()));
            addPolicyTypes(models, loader);
            registerModels(hints, models, loader);

            hints.resources().registerPattern("static/proxyAdmin/*");
            hints.resources().registerPattern("static/proxyAdmin/**");
            hints.resources().registerPattern("static/icons/*");
            hints.resources().registerPattern("static/icons/**");
            hints.resources().registerPattern("static/js/*");
            hints.resources().registerPattern("static/js/**");
        }

        private static void registerRpcMethods(RuntimeHints hints, Class<?> type) {
            for (Method method : type.getMethods()) {
                if (method.getDeclaringClass() == Object.class) {
                    continue;
                }
                hints.reflection().registerMethod(method, ExecutableMode.INVOKE);
            }
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().startsWith("$") || method.getName().contains("jacoco")) {
                    continue;
                }
                hints.reflection().registerMethod(method, ExecutableMode.INVOKE);
            }
        }

        private static void addPolicyTypes(Set<Class<?>> models, ClassLoader loader) {
            var resolver = new PathMatchingResourcePatternResolver(loader);
            try {
                for (var resource : resolver.getResources("classpath*:static/proxyAdmin/*.gwt.rpc")) {
                    try (var reader = new BufferedReader(new InputStreamReader(
                            resource.getInputStream(), StandardCharsets.UTF_8))) {
                        // GWT policy records start with a binary class name (including array descriptors).
                        // @FinalFields and @ClientFields are directives, not types.
                        String line;
                        while ((line = reader.readLine()) != null) {
                            int comma = line.indexOf(',');
                            if (comma < 0 || line.startsWith("@")) {
                                continue;
                            }
                            String name = line.substring(0, comma).trim();
                            try {
                                models.add(ClassUtils.resolveClassName(name, loader));
                            } catch (IllegalArgumentException ex) {
                                throw new IllegalStateException("Missing RPC type " + name + " in " + resource, ex);
                            }
                        }
                    }
                }
            } catch (IOException ex) {
                throw new UncheckedIOException("Cannot read GWT serialization policies", ex);
            }
        }

        private static void registerModels(RuntimeHints hints, Set<Class<?>> models, ClassLoader loader) {
            hints.reflection().registerType(CustomFieldSerializer.class, TYPE_CATEGORIES);
            hints.reflection().registerType(ServerCustomFieldSerializer.class, TYPE_CATEGORIES);
            // GWT resolves both serializer variants through the thread context class loader.
            Thread thread = Thread.currentThread();
            ClassLoader previous = thread.getContextClassLoader();
            try {
                thread.setContextClassLoader(loader);
                for (Class<?> type : models) {
                    hints.reflection().registerType(type, TYPE_CATEGORIES);
                    registerSerializer(hints, SerializabilityUtil.hasCustomFieldSerializer(type));
                    registerSerializer(hints, SerializabilityUtil.hasServerCustomFieldSerializer(type));
                }
            } finally {
                thread.setContextClassLoader(previous);
            }
        }

        private static void registerSerializer(RuntimeHints hints, Class<?> serializer) {
            if (serializer != null) {
                hints.reflection().registerType(serializer, TYPE_CATEGORIES);
            }
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class GwtRpcNativeConfiguration {
    private GwtRpcNativeConfiguration() {
    }
}
#endif
