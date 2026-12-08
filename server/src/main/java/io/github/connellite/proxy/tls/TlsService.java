package io.github.connellite.proxy.tls;

import io.github.connellite.proxy.dto.TlsStatus;
import io.github.connellite.proxy.tunnel.TunnelFingerprint;
import io.github.connellite.proxy.dto.AppSettings;
import io.netty.handler.codec.http3.Http3;
import io.netty.handler.codec.quic.QuicSslContext;
import io.netty.handler.codec.quic.QuicSslContextBuilder;
import io.netty.handler.ssl.ApplicationProtocolConfig;
import io.netty.handler.ssl.ApplicationProtocolNames;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import com.google.common.net.InetAddresses;
import com.google.common.net.InternetDomainName;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.List;

/**
 * TLS material for the HTTPS proxy and the DNS listeners (DoH, DoT, DoQ, DoH3):
 * accept a PEM certificate chain and private key (or file paths) and validate the pair.
 * No local CA is generated.
 */
@Slf4j
@Component
public class TlsService {

    public boolean hasCustomMaterial(AppSettings settings) {
        return hasCertificateMaterial(settings) || hasPrivateKeyMaterial(settings);
    }

    public boolean hasCustomPair(AppSettings settings) {
        return hasCertificateMaterial(settings) && hasPrivateKeyMaterial(settings);
    }

    public synchronized SslContext serverContext(AppSettings settings) throws Exception {
        return validatedMaterial(settings, "HTTPS").validated().context();
    }

    /** SHA-256 of the leaf certificate, or empty when no certificate is configured. */
    public String leafFingerprint(AppSettings settings) {
        if (!hasCertificateMaterial(settings)) {
            return "";
        }
        try {
            List<X509Certificate> chain = TlsCertificateValidator.parseCertificates(loadCertificateChain(settings));
            if (chain.isEmpty()) {
                return "";
            }
            return TunnelFingerprint.of(chain.get(0));
        } catch (Exception ex) {
            log.debug("Tunnel fingerprint was not computed: {}", ex.toString());
            return "";
        }
    }

    /** HTTPS context with ALPN for HTTP/2 and HTTP/1.1. Used by DNS-over-HTTPS. */
    public synchronized SslContext dohServerContext(AppSettings settings) throws Exception {
        TlsMaterial material = validatedMaterial(settings, "DoH").material();
        return SslContextBuilder.forServer(
                        new ByteArrayInputStream(material.certificateChain),
                        new ByteArrayInputStream(material.privateKey))
                .applicationProtocolConfig(new ApplicationProtocolConfig(
                        ApplicationProtocolConfig.Protocol.ALPN,
                        ApplicationProtocolConfig.SelectorFailureBehavior.NO_ADVERTISE,
                        ApplicationProtocolConfig.SelectedListenerFailureBehavior.ACCEPT,
                        ApplicationProtocolNames.HTTP_2,
                        ApplicationProtocolNames.HTTP_1_1))
                .build();
    }

    /** QUIC context with ALPN {@code doq}. */
    public synchronized QuicSslContext doqServerContext(AppSettings settings) throws Exception {
        TlsMaterial material = validatedMaterial(settings, "DoQ").material();
        List<X509Certificate> certs = TlsCertificateValidator.parseCertificates(material.certificateChain);
        return QuicSslContextBuilder.forServer(TlsCertificateValidator.readPrivateKey(material.privateKey), null, certs.toArray(X509Certificate[]::new))
                .applicationProtocols("doq")
                .build();
    }

    /** QUIC context with ALPN {@code h3}. Used by DNS-over-HTTP/3. */
    public synchronized QuicSslContext doh3ServerContext(AppSettings settings) throws Exception {
        TlsMaterial material = validatedMaterial(settings, "DoH3").material();
        List<X509Certificate> certs = TlsCertificateValidator.parseCertificates(material.certificateChain);
        return QuicSslContextBuilder.forServer(TlsCertificateValidator.readPrivateKey(material.privateKey), null, certs.toArray(X509Certificate[]::new))
                .applicationProtocols(Http3.supportedApplicationProtocols())
                .build();
    }

    /** TLS context with ALPN {@code dot}. */
    public synchronized SslContext dotServerContext(AppSettings settings) throws Exception {
        TlsMaterial material = validatedMaterial(settings, "DoT").material();
        return SslContextBuilder.forServer(
                        new ByteArrayInputStream(material.certificateChain),
                        new ByteArrayInputStream(material.privateKey))
                .applicationProtocolConfig(new ApplicationProtocolConfig(
                        ApplicationProtocolConfig.Protocol.ALPN,
                        ApplicationProtocolConfig.SelectorFailureBehavior.NO_ADVERTISE,
                        ApplicationProtocolConfig.SelectedListenerFailureBehavior.ACCEPT,
                        "dot"))
                .build();
    }

    public synchronized TlsStatus status(AppSettings settings) {
        TlsStatus status = new TlsStatus();
        status.setPrivateKeySaved(hasInlinePrivateKey(settings));
        if (!hasCustomMaterial(settings)) {
            if (settings != null && settings.isHttpsEnabled()) {
                status.setWarningValidation(
                        "HTTPS is enabled but no certificate chain / private key is configured");
            }
            return status;
        }
        try {
            TlsMaterial material = loadMaterial(settings);
            status = validate(settings, material).status();
            status.setUsingCustomCertificate(hasCustomPair(settings));
            status.setPrivateKeySaved(hasInlinePrivateKey(settings));
            return status;
        } catch (Exception ex) {
            status.setUsingCustomCertificate(hasCustomMaterial(settings));
            status.setWarningValidation(ex.getMessage());
            return status;
        }
    }

    public void validateSettingsOrThrow(AppSettings settings) {
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        if (StringUtils.isNotBlank(settings.getHttpsCertificateChain()) && StringUtils.isNotBlank(settings.getHttpsCertificatePath())) {
            throw new IllegalArgumentException("certificate data and file can't be set together");
        }
        if (StringUtils.isNotBlank(settings.getHttpsPrivateKey()) && StringUtils.isNotBlank(settings.getHttpsPrivateKeyPath())) {
            throw new IllegalArgumentException("private key data and file can't be set together");
        }
        if (settings.isAcmeEnabled()) {
            validateAcme(settings);
            return;
        }
        if (settings.isSelfSignedEnabled()) {
            SelfSignedCertificateService.requireName(settings.getHttpsServerName());
            return;
        }
        if (settings.isHttpsEnabled() || hasCustomMaterial(settings)) {
            requireValidPair(settings);
        }
    }

    /** True when the current certificate names the configured server name. */
    public boolean coversServerName(AppSettings settings) {
        if (settings == null || !hasCustomPair(settings)) {
            return false;
        }
        String serverName = StringUtils.trimToNull(settings.getHttpsServerName());
        if (serverName == null) {
            return false;
        }
        try {
            return TlsCertificateValidator.nameMatches(
                    TlsCertificateValidator.parseCertificates(loadCertificateChain(settings)).get(0), serverName);
        } catch (Exception ex) {
            return false;
        }
    }

    private void requireValidPair(AppSettings settings) {
        if (!hasCustomPair(settings)) {
            throw new IllegalArgumentException(
                    "Both certificate chain and private key are required (PEM content or file paths)");
        }
        TlsStatus status = status(settings);
        if (!status.isValidPair()) {
            throw new IllegalArgumentException(status.getWarningValidation() != null
                    ? status.getWarningValidation()
                    : "TLS certificate/private key pair is invalid");
        }
    }

    private static void validateAcme(AppSettings settings) {
        requireDnsName(settings.getHttpsServerName());
        if (!settings.isAcmeTermsAccepted()) {
            throw new IllegalArgumentException("ACME terms of service must be accepted");
        }
        int days = settings.getAcmeRenewWithinDays();
        if (days < 1 || days > 60) {
            throw new IllegalArgumentException("ACME renewal window must be between 1 and 60 days");
        }
        if (StringUtils.isBlank(settings.getAcmeHttpBindHost())) {
            throw new IllegalArgumentException("ACME HTTP-01 bind address is required");
        }
        AcmeCertificateService.directoryUri(settings.getAcmeDirectoryUrl());
        String email = StringUtils.trimToNull(settings.getAcmeContactEmail());
        if (email != null && !validEmail(email)) {
            throw new IllegalArgumentException("ACME contact email is invalid");
        }
    }

    private static boolean validEmail(String email) {
        if (StringUtils.containsWhitespace(email)) {
            return false;
        }
        int at = email.indexOf('@');
        if (at <= 0 || at != email.lastIndexOf('@')) {
            return false;
        }
        return InternetDomainName.isValid(email.substring(at + 1));
    }

    private static void requireDnsName(String serverName) {
        String name = StringUtils.trimToNull(serverName);
        if (name == null) {
            throw new IllegalArgumentException("ACME requires a DNS server name");
        }
        String bare = name.endsWith(".") ? name.substring(0, name.length() - 1) : name;
        if (InetAddresses.isInetAddress(bare)) {
            throw new IllegalArgumentException("ACME http-01 requires a DNS name, not an IP address");
        }
        if (!InternetDomainName.isValid(name)) {
            throw new IllegalArgumentException("ACME requires a DNS server name");
        }
    }

    private static TlsCertificateValidator.ValidatedTls validate(AppSettings settings, TlsMaterial material) {
        String serverName = StringUtils.trimToNull(settings != null ? settings.getHttpsServerName() : null);
        return TlsCertificateValidator.validate(material.certificateChain, material.privateKey, serverName);
    }

    private ValidatedMaterial validatedMaterial(AppSettings settings, String listener) throws Exception {
        if (!hasCustomPair(settings)) {
            throw new IllegalStateException(
                    listener + " requires a certificate chain and private key (PEM content or file paths)");
        }
        TlsMaterial material = loadMaterial(settings);
        TlsCertificateValidator.ValidatedTls validated = validate(settings, material);
        if (validated.context() == null) {
            throw new IllegalStateException(validated.status().getWarningValidation() != null
                    ? validated.status().getWarningValidation()
                    : "TLS certificate/private key pair is invalid");
        }
        log.info("Using TLS certificate for {} (subject={})", listener, validated.status().getSubject());
        return new ValidatedMaterial(material, validated);
    }

    private static TlsMaterial loadMaterial(AppSettings settings) throws Exception {
        return new TlsMaterial(loadCertificateChain(settings), loadPrivateKey(settings));
    }

    private static byte[] loadCertificateChain(AppSettings settings) throws Exception {
        return readCertificateChain(settings.getHttpsCertificateChain(), settings.getHttpsCertificatePath());
    }

    private static byte[] loadPrivateKey(AppSettings settings) throws Exception {
        return readPrivateKey(settings.getHttpsPrivateKey(), settings.getHttpsPrivateKeyPath());
    }

    /** PEM text or the file at {@code path}; both set is an error, neither is an empty array. */
    public static byte[] readCertificateChain(String inline, String path) throws Exception {
        return readPem(inline, path, "certificate data and file can't be set together", "reading cert file");
    }

    /** PEM text or the file at {@code path}; both set is an error, neither is an empty array. */
    public static byte[] readPrivateKey(String inline, String path) throws Exception {
        return readPem(inline, path, "private key data and file can't be set together", "reading key file");
    }

    private static byte[] readPem(String inline, String rawPath, String bothSet, String fileLabel) throws Exception {
        if (StringUtils.isNotBlank(rawPath)) {
            if (StringUtils.isNotBlank(inline)) {
                throw new IllegalArgumentException(bothSet);
            }
            Path path = Path.of(rawPath).toAbsolutePath().normalize();
            if (!Files.isRegularFile(path)) {
                throw new IllegalStateException(fileLabel + ": not found: " + path);
            }
            return Files.readAllBytes(path);
        }
        if (StringUtils.isNotBlank(inline)) {
            return inline.getBytes(StandardCharsets.UTF_8);
        }
        return new byte[0];
    }

    private static boolean hasCertificateMaterial(AppSettings settings) {
        return settings != null
                && (StringUtils.isNotBlank(settings.getHttpsCertificateChain()) || StringUtils.isNotBlank(settings.getHttpsCertificatePath()));
    }

    private static boolean hasPrivateKeyMaterial(AppSettings settings) {
        return settings != null
                && (StringUtils.isNotBlank(settings.getHttpsPrivateKey()) || StringUtils.isNotBlank(settings.getHttpsPrivateKeyPath()));
    }

    private static boolean hasInlinePrivateKey(AppSettings settings) {
        return settings != null && StringUtils.isNotBlank(settings.getHttpsPrivateKey());
    }

    private record ValidatedMaterial(TlsMaterial material, TlsCertificateValidator.ValidatedTls validated) {
    }

    private record TlsMaterial(byte[] certificateChain, byte[] privateKey) {
        private TlsMaterial(byte[] certificateChain, byte[] privateKey) {
            this.certificateChain = certificateChain != null ? certificateChain : new byte[0];
            this.privateKey = privateKey != null ? privateKey : new byte[0];
        }
    }
}
