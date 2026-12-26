package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.shredzone.acme4j.challenge.Http01Challenge;
import org.shredzone.acme4j.provider.GenericAcmeProvider;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

/**
 * {@link io.github.connellite.proxy.tls.TlsService} converts PEM keys through
 * BouncyCastle {@code KeyFactory} SPI. ACME orders sign JWS with jose4j.
 * GraalVM drops those provider classes unless registered.
 */
@Configuration
@ImportRuntimeHints(TlsNativeConfiguration.Hints.class)
public class TlsNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {

        private static final MemberCategory[] TYPE_CATEGORIES = {
                MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.ACCESS_DECLARED_FIELDS
        };

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            hints.reflection().registerType(BouncyCastleProvider.class, TYPE_CATEGORIES);
            hints.reflection().registerType(PEMParser.class, TYPE_CATEGORIES);
            hints.reflection().registerType(JcaPEMKeyConverter.class, TYPE_CATEGORIES);

            // BC KeyFactory / asymmetric configurators used for RSA, EC and EdEC PEM keys.
            var scanner = new NativeHintScanner(classLoader);
            var keyTypes = scanner.findTypeFamilies("org.bouncycastle.jcajce.provider.asymmetric",
                    "RSA", "EC", "EdEC", "rsa.KeyFactorySpi", "ec.KeyFactorySpi", "edec.KeyFactorySpi");
            for (String name : keyTypes) {
                hints.reflection().registerType(TypeReference.of(name), TYPE_CATEGORIES);
            }

            hints.reflection().registerType(GenericAcmeProvider.class, TYPE_CATEGORIES);
            hints.reflection().registerType(Http01Challenge.class, TYPE_CATEGORIES);
            registerTypeName(hints, classLoader, "org.jose4j.jws.JsonWebSignature");
            registerTypeName(hints, classLoader, "org.jose4j.jwa.AlgorithmFactoryFactory");
            registerTypeName(hints, classLoader, "org.jose4j.jws.EcdsaUsingShaAlgorithm$EcdsaP256UsingSha256");
            registerTypeName(hints, classLoader, "org.jose4j.jws.RsaUsingShaAlgorithm$RsaSha256");

            hints.resources().registerPattern("org/bouncycastle/x509/CertPathReviewerMessages*.properties");
            hints.resources().registerPattern("mozilla/public-suffix-list.txt");
            hints.resources().registerPattern("META-INF/services/org.shredzone.acme4j.provider.AcmeProvider");
            hints.resources().registerPattern("META-INF/services/org.jose4j.*");
        }

        private static void registerTypeName(RuntimeHints hints, ClassLoader classLoader, String className) {
            try {
                Class<?> type = Class.forName(className, false, classLoader);
                hints.reflection().registerType(type, TYPE_CATEGORIES);
            } catch (ClassNotFoundException | LinkageError ignored) {
                // Optional / multi-release class missing on this JDK — skip.
            }
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class TlsNativeConfiguration {
    private TlsNativeConfiguration() {
    }
}
#endif
