package io.github.connellite.proxy.tls;

import io.github.connellite.proxy.dto.TlsStatus;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SelfSignedCertificateServiceTest {

    private static final SelfSignedSubject SUBJECT =
            SelfSignedSubject.of("ru", "Moscow", "Moscow", "Example LLC", "IT", "admin@example.com");

    @Test
    void issuesAPairForADnsName() throws Exception {
        SelfSignedCertificateService.Pem pem = SelfSignedCertificateService.generate("app.example.com", SelfSignedSubject.EMPTY);

        TlsCertificateValidator.ValidatedTls tls = validate(pem, "app.example.com");
        X509Certificate leaf = TlsCertificateValidator.parseCertificates(bytes(pem.certificate())).get(0);

        assertThat(tls.status().isValidPair()).isTrue();
        assertThat(tls.status().isValidChain()).isTrue();
        assertThat(tls.status().getKeyType()).isEqualTo("ECDSA");
        assertThat(tls.status().getDnsNames()).contains("app.example.com");
        assertThat(tls.status().getSubject()).isEqualTo("CN=app.example.com");
        assertThat(TlsCertificateValidator.nameMatches(leaf, "app.example.com")).isTrue();
        assertThat(TlsCertificateValidator.nameMatches(leaf, "other.example.com")).isFalse();
        assertThat(pem.privateKey()).startsWith("-----BEGIN PRIVATE KEY-----");
    }

    @Test
    void issuesAPairForAnIpAddress() throws Exception {
        SelfSignedCertificateService.Pem pem = SelfSignedCertificateService.generate("192.0.2.10", SelfSignedSubject.EMPTY);

        X509Certificate leaf = TlsCertificateValidator.parseCertificates(bytes(pem.certificate())).get(0);

        assertThat(validate(pem, "192.0.2.10").status().isValidPair()).isTrue();
        assertThat(TlsCertificateValidator.nameMatches(leaf, "192.0.2.10")).isTrue();
    }

    @Test
    void writesTheOptionalFieldsIntoTheSubject() throws Exception {
        SelfSignedCertificateService.Pem pem = SelfSignedCertificateService.generate("app.example.com", SUBJECT);

        String subject = validate(pem, "app.example.com").status().getSubject();

        assertThat(subject).contains("C=RU", "ST=Moscow", "L=Moscow", "O=Example LLC", "OU=IT", "CN=app.example.com");
        assertThat(subject).contains("EMAILADDRESS=admin@example.com");
    }

    @Test
    void asksForANewCertificateWhenTheNameOrSubjectChanges() throws Exception {
        SelfSignedCertificateService.Pem pem = SelfSignedCertificateService.generate("app.example.com", SUBJECT);

        assertThat(needsNew(pem, "app.example.com", SUBJECT)).isFalse();
        assertThat(needsNew(pem, "api.example.com", SUBJECT)).isTrue();
        assertThat(needsNew(pem, "app.example.com", SelfSignedSubject.EMPTY)).isTrue();
        assertThat(needsNew(pem, "app.example.com",
                SelfSignedSubject.of("RU", "Moscow", "Moscow", "Example LLC", "Ops", "admin@example.com"))).isTrue();
        assertThat(SelfSignedCertificateService.needsNew(null, null, null, null, "app.example.com", SUBJECT)).isTrue();
    }

    @Test
    void refusesNamesThatAreNotHostsOrAddresses() {
        assertThatThrownBy(() -> SelfSignedCertificateService.requireName(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SelfSignedCertificateService.requireName("not a name")).isInstanceOf(IllegalArgumentException.class);
        assertThat(SelfSignedCertificateService.requireName(" proxy.example.com ")).isEqualTo("proxy.example.com");
    }

    @Test
    void checksTheOptionalFields() {
        assertThat(SelfSignedSubject.of(" ", "", null, " Example ", null, null))
                .isEqualTo(new SelfSignedSubject(null, null, null, "Example", null, null));
        assertThatThrownBy(() -> SelfSignedSubject.of("RUS", null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SelfSignedSubject.of(null, null, null, null, null, "not-an-email"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SelfSignedSubject.of(null, null, null, "x".repeat(65), null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static boolean needsNew(SelfSignedCertificateService.Pem pem, String name, SelfSignedSubject subject) {
        return SelfSignedCertificateService.needsNew(pem.certificate(), null, pem.privateKey(), null, name, subject);
    }

    private static TlsCertificateValidator.ValidatedTls validate(SelfSignedCertificateService.Pem pem, String name) {
        TlsCertificateValidator.ValidatedTls tls = TlsCertificateValidator.validate(
                bytes(pem.certificate()), bytes(pem.privateKey()), name);
        TlsStatus status = tls.status();
        assertThat(status.getWarningValidation()).as("warning").isNull();
        return tls;
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}
