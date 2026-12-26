package io.github.connellite.proxy.config.hint;

#if SPRING_BOOT_4
import io.github.connellite.proxy.proxy.ssh.ProxyGssAuthenticator;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.session.ClientConnectionServiceFactory;
import org.apache.sshd.common.file.root.RootedFileSystemProvider;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactory;
import org.apache.sshd.common.io.nio2.Nio2ServiceFactoryFactory;
import org.apache.sshd.common.random.JceRandom;
import org.apache.sshd.common.util.SshdEventListener;
import org.apache.sshd.common.util.security.SecurityProviderRegistrar;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.auth.gss.GSSAuthenticator;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.apache.sshd.server.session.ServerConnectionServiceFactory;
import org.apache.sshd.sftp.server.SftpSubsystem;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;
import org.springframework.aot.hint.ExecutableMode;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Provider;
import java.security.Signature;
import java.security.cert.CertificateFactory;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;

/**
 * Apache Mina SSHD uses JDK proxies for event listeners and reflective SPI/registrars.
 * Spring AOT turns these {@link RuntimeHints} into native-image metadata (same pattern as
 * the other hint configs) — no separate {@code META-INF/native-image/*.json} needed.
 */
@Configuration
@ImportRuntimeHints(SshdNativeConfiguration.Hints.class)
public class SshdNativeConfiguration {

    static final class Hints implements RuntimeHintsRegistrar {

        private static final MemberCategory[] TYPE_CATEGORIES = {
                MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS,
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.ACCESS_DECLARED_FIELDS
        };

        /** JCA types whose {@code getInstance} SSHD resolves via {@code Class.getDeclaredMethod}. */
        private static final Class<?>[] JCA_ENTITY_TYPES = {
                AlgorithmParameters.class,
                KeyFactory.class,
                KeyPairGenerator.class,
                MessageDigest.class,
                Signature.class,
                CertificateFactory.class,
                Cipher.class,
                KeyAgreement.class,
                Mac.class
        };

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            var scanner = new NativeHintScanner(classLoader);
            // SFTP server: listener proxy per subsystem, chrooted file system per channel.
            var listeners = scanner.findInterfaces("org.apache.sshd", new AssignableTypeFilter(SshdEventListener.class));
            for (String listener : listeners) {
                hints.proxies().registerJdkProxy(TypeReference.of(listener));
            }

            var registrars = scanner.findImplementations(SecurityProviderRegistrar.class.getPackageName(), SecurityProviderRegistrar.class);
            for (String registrar : registrars) {
                hints.reflection().registerType(TypeReference.of(registrar), TYPE_CATEGORIES);
            }

            // gssapi-with-mic (Kerberos via keytab)
            for (String name : scanner.findAllTypes(GSSAuthenticator.class.getPackageName())) {
                hints.reflection().registerType(TypeReference.of(name), TYPE_CATEGORIES);
            }
            hints.reflection().registerType(ProxyGssAuthenticator.class, TYPE_CATEGORIES);

            for (Class<?> type : new Class<?>[] {
                    SshClient.class,
                    SshServer.class,
                    SimpleGeneratorHostKeyProvider.class,
                    Nio2ServiceFactoryFactory.class,
                    Nio2ServiceFactory.class,
                    JceRandom.class,
                    ClientConnectionServiceFactory.class,
                    ServerConnectionServiceFactory.class,
                    SftpSubsystemFactory.class,
                    SftpSubsystem.class,
                    RootedFileSystemProvider.class
            }) {
                hints.reflection().registerType(type, TYPE_CATEGORIES);
            }

            for (Class<?> type : JCA_ENTITY_TYPES) {
                registerJcaGetInstance(hints, type);
            }

            // ECCurves.<clinit> loads named curves (nistp256/384/521) via AlgorithmParameters "EC".
            // SunEC and BouncyCastle both resolve the implementation by class name.
            for (String typeName : new String[] {
                    "sun.security.util.ECParameters",
                    "sun.security.util.CurveDB",
                    "sun.security.util.NamedCurve",
                    "sun.security.ec.SunEC",
                    "org.bouncycastle.jcajce.provider.asymmetric.ec.AlgorithmParametersSpi",
                    "org.bouncycastle.jcajce.provider.asymmetric.edec.KeyPairGeneratorSpi",
                    "org.bouncycastle.jcajce.provider.asymmetric.edec.KeyPairGeneratorSpi$Ed25519",
                    "org.bouncycastle.jcajce.provider.asymmetric.edec.KeyPairGeneratorSpi$EdDSA",
                    // SUN and BouncyCastle SHA-256. SSHD asks its own provider chain for MessageDigest.
                    "sun.security.provider.DigestBase",
                    "sun.security.provider.SHA2",
                    "sun.security.provider.SHA2$SHA256",
                    "org.bouncycastle.jcajce.provider.digest.SHA256",
                    "org.bouncycastle.jcajce.provider.digest.SHA256$Digest",
                    "org.bouncycastle.jcajce.provider.digest.SHA256$Mappings",
                    "org.bouncycastle.jcajce.provider.asymmetric.edec.KeyAgreementSpi",
                    "org.bouncycastle.jcajce.provider.asymmetric.edec.KeyAgreementSpi$X25519",
                    "org.bouncycastle.jcajce.provider.asymmetric.edec.KeyAgreementSpi$X448",
                    // JAAS loads the keytab login module by name; JGSS resolves the Kerberos mechanism
                    // from the SunJGSS provider by class name.
                    "com.sun.security.auth.module.Krb5LoginModule",
                    "sun.security.jgss.SunProvider",
                    "sun.security.jgss.krb5.Krb5MechFactory"
            }) {
                registerTypeName(hints, classLoader, typeName);
            }

            hints.resources().registerPattern("org/apache/sshd/sshd-version.properties");
            // Krb5LoginModule.commit and javax.security.auth.Subject format messages from these JDK bundles
            hints.resources().registerResourceBundle("sun.security.util.Resources");
            hints.resources().registerResourceBundle("sun.security.util.AuthResources");
        }

        private static void registerTypeName(RuntimeHints hints, ClassLoader classLoader, String className) {
            try {
                Class<?> type = Class.forName(className, false, classLoader);
                hints.reflection().registerType(type, TYPE_CATEGORIES);
            } catch (ClassNotFoundException | LinkageError ignored) {
                // Optional on this JDK — the other provider's class still covers named curves.
            }
        }

        private static void registerJcaGetInstance(RuntimeHints hints, Class<?> type) {
            try {
                hints.reflection().registerMethod(
                        type.getDeclaredMethod("getInstance", String.class), ExecutableMode.INVOKE);
                hints.reflection().registerMethod(
                        type.getDeclaredMethod("getInstance", String.class, String.class), ExecutableMode.INVOKE);
                hints.reflection().registerMethod(
                        type.getDeclaredMethod("getInstance", String.class, Provider.class), ExecutableMode.INVOKE);
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("JCA getInstance missing on " + type.getName(), e);
            }
        }
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class SshdNativeConfiguration {
    private SshdNativeConfiguration() {
    }
}
#endif
