package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
import com.github.benmanes.caffeine.jcache.spi.CaffeineCachingProvider;
import io.github.connellite.proxy.config.ReferenceJCacheRegionFactory;
import io.github.connellite.proxy.config.SqliteDialect;
import io.github.connellite.proxy.config.SqliteDialectResolver;
import io.github.connellite.proxy.model.SiteCertificate;
import io.github.connellite.proxy.model.SiteCertificateSource;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolver;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

/**
 * Keep Hibernate SQLite dialect reachable for GraalVM native images.
 * Hibernate resolves it from JDBC metadata, so AOT/native analysis would otherwise drop the class.
 */
@Configuration
@ImportRuntimeHints(HibernateNativeConfiguration.Hints.class)
public class HibernateNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            MemberCategory[] categories = {
                    MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
                    MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                    MemberCategory.INVOKE_PUBLIC_METHODS,
                    MemberCategory.INVOKE_DECLARED_METHODS,
                    MemberCategory.ACCESS_DECLARED_FIELDS
            };
            hints.reflection().registerType(SqliteDialect.class, categories);
            hints.resources().registerPattern("META-INF/services/" + DialectResolver.class.getName());
            hints.reflection().registerType(SqliteDialectResolver.class, categories);
            hints.reflection().registerType(ReferenceJCacheRegionFactory.class, categories);
            hints.reflection().registerType(CaffeineCachingProvider.class, categories);
            // Enum.valueOf and the certificate entity are used when an ACME site order reads SOURCE.
            hints.reflection().registerType(SiteCertificateSource.class, categories);
            hints.reflection().registerType(SiteCertificate.class, categories);
            hints.resources().registerPattern("reference.conf");
            hints.resources().registerPattern("application.conf");
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class HibernateNativeConfiguration {
    private HibernateNativeConfiguration() {
    }
}
#endif
