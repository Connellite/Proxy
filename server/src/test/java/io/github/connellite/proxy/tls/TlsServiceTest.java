package io.github.connellite.proxy.tls;

import io.github.connellite.proxy.config.AppConfig;
import io.github.connellite.proxy.config.feature.BouncyCastleFeature;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.TlsStatus;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.shredzone.acme4j.util.KeyPairUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.io.Writer;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.Provider;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class TlsServiceTest {

    @Test
    void springAndNativeFeatureReuseTheRegisteredProvider() {
        var feature = new BouncyCastleFeature();
        feature.afterRegistration(null);
        Provider registered = Security.getProvider("BC");
        assertThat(registered).isNotNull();
        try (var context = new AnnotationConfigApplicationContext(AppConfig.class)) {
            feature.afterRegistration(null);
            assertThat(context.getBean("bouncyCastleProvider", Provider.class)).isSameAs(registered);
            assertThat(BouncyCastle.provider()).isSameAs(registered);
        }
    }

    @Test
    void loadsAWrittenCertificatePair(@TempDir Path directory) throws Exception {
        var provider = BouncyCastle.provider();
        KeyPair key = KeyPairUtils.createECKeyPair("secp256r1");
        Instant now = Instant.now();
        X500Name subject = new X500Name("CN=example.test");
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                subject,
                BigInteger.ONE,
                Date.from(now.minus(Duration.ofDays(1))),
                Date.from(now.plus(Duration.ofDays(30))),
                subject,
                key.getPublic());
        builder.addExtension(Extension.subjectAlternativeName, false,
                new GeneralNames(new GeneralName(GeneralName.dNSName, "example.test")));
        X509Certificate certificate = new JcaX509CertificateConverter()
                .setProvider(provider)
                .getCertificate(builder.build(new JcaContentSignerBuilder("SHA256withECDSA").build(key.getPrivate())));

        Path certificateFile = directory.resolve("cert.pem");
        Path keyFile = directory.resolve("key.pem");
        try (JcaPEMWriter writer = new JcaPEMWriter(Files.newBufferedWriter(certificateFile))) {
            writer.writeObject(certificate);
        }
        try (Writer writer = Files.newBufferedWriter(keyFile, StandardCharsets.UTF_8)) {
            KeyPairUtils.writeKeyPair(key, writer);
        }

        AppSettings settings = new AppSettings();
        settings.setHttpsServerName("example.test");
        settings.setHttpsCertificatePath(certificateFile.toString());
        settings.setHttpsPrivateKeyPath(keyFile.toString());

        TlsStatus status = new TlsService().status(settings);

        assertThat(status.getWarningValidation()).isNull();
        assertThat(status.isValidPair()).isTrue();
        assertThat(status.isValidCert()).isTrue();
        assertThat(status.isValidKey()).isTrue();
    }
}
