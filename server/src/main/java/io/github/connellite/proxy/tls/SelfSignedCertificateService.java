package io.github.connellite.proxy.tls;

import com.google.common.net.InetAddresses;
import com.google.common.net.InternetDomainName;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.TlsStatus;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.model.RelayRouteMode;
import io.github.connellite.proxy.model.SiteCertificate;
import io.github.connellite.proxy.model.SiteCertificateSource;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.repository.RelayRouteRepository;
import io.github.connellite.proxy.repository.SiteCertificateRepository;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.site.SiteCatalog;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Issues self-signed certificates for the server name and for sites, and issues a new one when the
 * name changes or the current one is close to expiry. Browsers warn about them until the certificate
 * is trusted on the device.
 */
@Slf4j
@Component
public class SelfSignedCertificateService {

    static final int VALID_DAYS = 825;
    static final int RENEW_WITHIN_DAYS = 30;
    private static final long TWELVE_HOURS_MS = 12L * 60 * 60 * 1000;
    private static final String DIRECTORY = "self-signed";
    private static final String SERVER_DIRECTORY = "server";
    private static final String SITES_DIRECTORY = "sites";

    private final SettingsService settingsService;
    private final ProxyServerManager proxyServerManager;
    private final RelayRouteRepository routes;
    private final SiteCertificateRepository siteCertificates;
    private final SiteCatalog siteCatalog;
    private final Path dataDir;

    public SelfSignedCertificateService(SettingsService settingsService,
                                        ProxyServerManager proxyServerManager,
                                        RelayRouteRepository routes,
                                        SiteCertificateRepository siteCertificates,
                                        SiteCatalog siteCatalog,
                                        @Qualifier("dataDir") Path dataDir) {
        this.settingsService = settingsService;
        this.proxyServerManager = proxyServerManager;
        this.routes = routes;
        this.siteCertificates = siteCertificates;
        this.siteCatalog = siteCatalog;
        this.dataDir = dataDir;
    }

    /** DNS name or IP; the certificate carries it as a DNS or IP subject alternative name. */
    public static String requireName(String raw) {
        String name = StringUtils.trimToNull(raw);
        if (name == null) {
            throw new IllegalArgumentException("A self-signed certificate needs a server name");
        }
        if (!InetAddresses.isInetAddress(name) && !InternetDomainName.isValid(name)) {
            throw new IllegalArgumentException("A self-signed certificate needs a DNS name or an IP address");
        }
        return name;
    }

    /** Points the settings at a certificate for the server name, generating one when needed. The caller saves. */
    public void ensureServer(AppSettings settings) throws Exception {
        String name = requireName(settings.getHttpsServerName());
        SelfSignedSubject subject = serverSubject(settings);
        if (!needsNew(settings.getHttpsCertificateChain(), settings.getHttpsCertificatePath(),
                settings.getHttpsPrivateKey(), settings.getHttpsPrivateKeyPath(), name, subject)) {
            return;
        }
        Path directory = dataDir.resolve(DIRECTORY).resolve(SERVER_DIRECTORY);
        write(directory, name, subject);
        settings.setHttpsCertificatePath(directory.resolve("cert.pem").toAbsolutePath().toString());
        settings.setHttpsCertificateChain(null);
        settings.setHttpsPrivateKeyPath(directory.resolve("key.pem").toAbsolutePath().toString());
        settings.setHttpsPrivateKey(null);
        log.info("Self-signed certificate issued for {}", name);
    }

    /** Points the row at a certificate for {@code name}, generating one when needed. The caller saves. */
    public void ensureSite(String name, SiteCertificate certificate) throws Exception {
        requireName(name);
        SelfSignedSubject subject = siteSubject(certificate);
        if (!needsNew(certificate.getCertificateChain(), certificate.getCertificatePath(),
                certificate.getPrivateKey(), certificate.getPrivateKeyPath(), name, subject)) {
            return;
        }
        Path directory = dataDir.resolve(DIRECTORY).resolve(SITES_DIRECTORY).resolve(name);
        write(directory, name, subject);
        certificate.setCertificatePath(directory.resolve("cert.pem").toAbsolutePath().toString());
        certificate.setCertificateChain(null);
        certificate.setPrivateKeyPath(directory.resolve("key.pem").toAbsolutePath().toString());
        certificate.setPrivateKey(null);
        log.info("Self-signed certificate issued for site {}", name);
    }

    @Scheduled(fixedDelay = TWELVE_HOURS_MS, initialDelay = TWELVE_HOURS_MS)
    public void renew() {
        renewServer();
        for (Long routeId : siteCertificates.findRouteIdsBySource(SiteCertificateSource.SELF_SIGNED)) {
            renewSite(routeId);
        }
    }

    private void renewServer() {
        AppSettings settings = settingsService.get();
        if (!settings.isSelfSignedEnabled()) {
            return;
        }
        try {
            if (!needsNew(settings.getHttpsCertificateChain(), settings.getHttpsCertificatePath(),
                    settings.getHttpsPrivateKey(), settings.getHttpsPrivateKeyPath(), settings.getHttpsServerName(),
                    serverSubject(settings))) {
                return;
            }
            ensureServer(settings);
            settingsService.save(settings);
            proxyServerManager.restart();
        } catch (Exception ex) {
            log.error("Self-signed certificate renewal failed", ex);
        }
    }

    private void renewSite(long routeId) {
        RelayRoute route = routes.findById(routeId).orElse(null);
        SiteCertificate certificate = siteCertificates.findByRoute_Id(routeId).orElse(null);
        if (route == null || route.getMode() != RelayRouteMode.HTTPS || certificate == null
                || certificate.getSource() != SiteCertificateSource.SELF_SIGNED) {
            return;
        }
        try {
            if (!needsNew(certificate.getCertificateChain(), certificate.getCertificatePath(),
                    certificate.getPrivateKey(), certificate.getPrivateKeyPath(), route.getName(),
                    siteSubject(certificate))) {
                return;
            }
            ensureSite(route.getName(), certificate);
            siteCertificates.save(certificate);
            siteCatalog.reload();
        } catch (Exception ex) {
            log.error("Self-signed certificate renewal for site {} failed", route.getName(), ex);
        }
    }

    public static SelfSignedSubject serverSubject(AppSettings settings) {
        return new SelfSignedSubject(settings.getSelfSignedCountry(), settings.getSelfSignedState(),
                settings.getSelfSignedLocality(), settings.getSelfSignedOrganization(),
                settings.getSelfSignedUnit(), settings.getSelfSignedEmail());
    }

    public static SelfSignedSubject siteSubject(SiteCertificate certificate) {
        return new SelfSignedSubject(certificate.getSubjectCountry(), certificate.getSubjectState(),
                certificate.getSubjectLocality(), certificate.getSubjectOrganization(),
                certificate.getSubjectUnit(), certificate.getSubjectEmail());
    }

    /**
     * Missing, unreadable, issued for another name or subject, or expiring within
     * {@value #RENEW_WITHIN_DAYS} days.
     */
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    static boolean needsNew(String chainText, String chainPath, String keyText, String keyPath, String name,
                            SelfSignedSubject subject) {
        try {
            byte[] chain = TlsService.readCertificateChain(chainText, chainPath);
            byte[] key = TlsService.readPrivateKey(keyText, keyPath);
            if (chain.length == 0 || key.length == 0) {
                return true;
            }
            TlsStatus status = TlsCertificateValidator.validate(chain, key, name).status();
            X509Certificate leaf = TlsCertificateValidator.parseCertificates(chain).get(0);
            if (!status.isValidPair() || status.getNotAfter() == null
                    || !TlsCertificateValidator.nameMatches(leaf, name)
                    || !X500Name.getInstance(leaf.getSubjectX500Principal().getEncoded()).equals(subject.toX500Name(name))) {
                return true;
            }
            return !status.getNotAfter().isAfter(Instant.now().plus(Duration.ofDays(RENEW_WITHIN_DAYS)));
        } catch (Exception ex) {
            return true;
        }
    }

    private static void write(Path directory, String name, SelfSignedSubject subject) throws Exception {
        Files.createDirectories(directory);
        Pem pem = generate(name, subject);
        Path certificateTemporary = directory.resolve("cert.pem.tmp");
        Path keyTemporary = directory.resolve("key.pem.tmp");
        Files.writeString(certificateTemporary, pem.certificate(), StandardCharsets.US_ASCII);
        Files.writeString(keyTemporary, pem.privateKey(), StandardCharsets.US_ASCII);
        AcmeCertificateService.moveReplacing(keyTemporary, directory.resolve("key.pem"));
        AcmeCertificateService.moveReplacing(certificateTemporary, directory.resolve("cert.pem"));
    }

    /** ECDSA P-256, SHA-256, a leaf for TLS servers: not a CA. */
    static Pem generate(String name, SelfSignedSubject fields) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"), new SecureRandom());
        KeyPair keyPair = generator.generateKeyPair();

        X500Name subject = fields.toX500Name(name);
        Instant now = Instant.now();
        X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                subject,
                new BigInteger(64, new SecureRandom()).setBit(63),
                Date.from(now.minus(Duration.ofDays(1))),
                Date.from(now.plus(Duration.ofDays(VALID_DAYS))),
                subject,
                keyPair.getPublic());
        GeneralName alternative = InetAddresses.isInetAddress(name)
                ? new GeneralName(GeneralName.iPAddress, name)
                : new GeneralName(GeneralName.dNSName, name);
        builder.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(alternative));
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        builder.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
        X509Certificate certificate = new JcaX509CertificateConverter()
                .getCertificate(builder.build(new JcaContentSignerBuilder("SHA256withECDSA").build(keyPair.getPrivate())));

        return new Pem(toPem(certificate), toPem(new JcaPKCS8Generator(keyPair.getPrivate(), null).generate()));
    }

    private static String toPem(Object object) throws Exception {
        StringWriter text = new StringWriter();
        try (JcaPEMWriter writer = new JcaPEMWriter(text)) {
            writer.writeObject(object);
        }
        return text.toString();
    }

    record Pem(String certificate, String privateKey) {
    }
}
