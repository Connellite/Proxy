package io.github.connellite.proxy.tls;

import io.github.connellite.proxy.dto.TlsStatus;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.apache.http.conn.ssl.DefaultHostnameVerifier;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.springframework.stereotype.Service;

import javax.net.ssl.SSLException;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import javax.security.auth.x500.X500Principal;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.CertPathBuilder;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXBuilderParameters;
import java.security.cert.PKIXRevocationChecker;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CertSelector;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Checks a PEM certificate chain and private key: dates, trust anchor, server name, and that the pair loads.
 * Spring creates the bean at startup, which registers the Bouncy Castle provider.
 */
@Service
public class TlsCertificateValidator {

    private static final int SAN_DNS = 2;
    private static final int SAN_IP = 7;
    private static final String REVOCATION_DISABLED_PROPERTY = "proxy.tls.revocation.disabled";
    private static final DefaultHostnameVerifier HOSTNAME_VERIFIER = new DefaultHostnameVerifier();
    /** RFC 2253 prints the email attribute as a hex OID without a keyword. */
    private static final Map<String, String> NAME_KEYWORDS = Map.of("1.2.840.113549.1.9.1", "EMAILADDRESS");

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    public static ValidatedTls validate(byte[] certificateChain, byte[] privateKey, String serverName) {
        TlsStatus status = new TlsStatus();
        String warning = null;

        if (certificateChain.length > 0) {
            try {
                List<X509Certificate> certs = parseCertificates(certificateChain);
                X509Certificate leaf = certs.get(0);
                status.setSubject(leaf.getSubjectX500Principal().getName(X500Principal.RFC2253, NAME_KEYWORDS));
                status.setIssuer(leaf.getIssuerX500Principal().getName(X500Principal.RFC2253, NAME_KEYWORDS));
                status.setNotBefore(leaf.getNotBefore().toInstant());
                status.setNotAfter(leaf.getNotAfter().toInstant());
                status.setDnsNames(collectNames(leaf));
                leaf.checkValidity();
                status.setValidCert(true);

                String chainWarning = validateChain(certs);
                if (chainWarning == null) {
                    status.setValidChain(true);
                } else {
                    warning = chainWarning;
                }
                if (serverName != null && !nameMatches(leaf, serverName)) {
                    String snWarn = "certificate does not match server name \"" + serverName + "\"";
                    warning = warning == null ? snWarn : warning + "; " + snWarn;
                }
            } catch (Exception ex) {
                status.setValidCert(false);
                warning = "certificate: " + ex.getMessage();
            }
        }

        if (privateKey.length > 0) {
            try {
                status.setKeyType(detectKeyType(privateKey));
                status.setValidKey(true);
            } catch (Exception ex) {
                status.setValidKey(false);
                String keyWarn = "private key: " + ex.getMessage();
                warning = warning == null ? keyWarn : warning + "; " + keyWarn;
            }
        }

        SslContext context = null;
        if (status.isValidCert() && status.isValidKey()) {
            try {
                context = SslContextBuilder.forServer(
                        new ByteArrayInputStream(certificateChain),
                        new ByteArrayInputStream(privateKey)).build();
                status.setValidPair(true);
            } catch (Exception ex) {
                String pairWarn = "certificate-key pair: " + ex.getMessage();
                warning = warning == null ? pairWarn : warning + "; " + pairWarn;
            }
        }

        status.setWarningValidation(warning);
        return new ValidatedTls(status, context);
    }

    public static List<X509Certificate> parseCertificates(byte[] pem) throws Exception {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        Collection<? extends java.security.cert.Certificate> parsed;
        try (InputStream in = new ByteArrayInputStream(pem)) {
            parsed = factory.generateCertificates(in);
        }
        if (parsed == null || parsed.isEmpty()) {
            throw new IllegalArgumentException("empty certificate");
        }
        List<X509Certificate> certs = new ArrayList<>();
        for (java.security.cert.Certificate certificate : parsed) {
            certs.add((X509Certificate) certificate);
        }
        return certs;
    }

    public static PrivateKey readPrivateKey(byte[] pem) throws Exception {
        try (PEMParser parser = new PEMParser(new StringReader(new String(pem, StandardCharsets.UTF_8)))) {
            Object object = parser.readObject();
            while (object != null) {
                PrivateKey key = toPrivateKey(object);
                if (key != null) {
                    return key;
                }
                object = parser.readObject();
            }
        }
        throw new IllegalArgumentException("no valid keys were found");
    }

    public static boolean nameMatches(X509Certificate cert, String serverName) {
        try {
            HOSTNAME_VERIFIER.verify(serverName, cert);
            return true;
        } catch (SSLException ex) {
            return false;
        }
    }

    private static String detectKeyType(byte[] pem) throws Exception {
        try (PEMParser parser = new PEMParser(new StringReader(new String(pem, StandardCharsets.UTF_8)))) {
            Object object = parser.readObject();
            while (object != null) {
                PrivateKey key = toPrivateKey(object);
                if (key != null) {
                    String algorithm = key.getAlgorithm();
                    return switch (algorithm.toUpperCase(Locale.ROOT)) {
                        case "RSA" -> "RSA";
                        case "EC", "ECDSA" -> "ECDSA";
                        case "ED25519", "EDDSA" -> throw new IllegalArgumentException(
                                "ED25519 keys are not supported by browsers; did you mean to use X25519 for key exchange?");
                        default -> algorithm;
                    };
                }
                object = parser.readObject();
            }
        }
        throw new IllegalArgumentException("no valid keys were found");
    }

    private static PrivateKey toPrivateKey(Object object) throws Exception {
        JcaPEMKeyConverter converter = new JcaPEMKeyConverter().setProvider(BouncyCastleProvider.PROVIDER_NAME);
        if (object instanceof PEMKeyPair pemKeyPair) {
            if (pemKeyPair.getPublicKeyInfo() == null) {
                return converter.getPrivateKey(pemKeyPair.getPrivateKeyInfo());
            }
            return converter.getKeyPair(pemKeyPair).getPrivate();
        }
        if (object instanceof PrivateKeyInfo privateKeyInfo) {
            return converter.getPrivateKey(privateKeyInfo);
        }
        return null;
    }

    /**
     * The chain is valid when the leaf links to a trust anchor: a JVM root, or a
     * self-signed CA included in the uploaded PEM (an internal root is enough).
     */
    private static String validateChain(List<X509Certificate> certs) {
        try {
            Set<TrustAnchor> anchors = new HashSet<>();
            try {
                anchors.addAll(systemTrustAnchors());
            } catch (Exception ignored) {
                // A chain that carries its own root does not need the system store.
            }
            for (X509Certificate cert : certs) {
                if (isSelfSigned(cert)) {
                    anchors.add(new TrustAnchor(cert, null));
                }
            }
            if (anchors.isEmpty()) {
                return "certificate chain has no trust anchor";
            }
            X509CertSelector selector = new X509CertSelector();
            selector.setCertificate(certs.get(0));
            PKIXBuilderParameters params = new PKIXBuilderParameters(anchors, selector);
            params.addCertStore(java.security.cert.CertStore.getInstance(
                    "Collection",
                    new java.security.cert.CollectionCertStoreParameters(certs)));
            CertPathBuilder builder = CertPathBuilder.getInstance("PKIX");
            params.setRevocationEnabled(false);
            if (!Boolean.getBoolean(REVOCATION_DISABLED_PROPERTY)) {
                PKIXRevocationChecker revocation = (PKIXRevocationChecker) builder.getRevocationChecker();
                revocation.setOptions(EnumSet.of(PKIXRevocationChecker.Option.SOFT_FAIL));
                params.addCertPathChecker(revocation);
            }
            builder.build(params);
            return null;
        } catch (Exception ex) {
            String detail = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            return "certificate chain is not valid: " + detail;
        }
    }

    private static boolean isSelfSigned(X509Certificate cert) {
        if (!cert.getSubjectX500Principal().equals(cert.getIssuerX500Principal())) {
            return false;
        }
        try {
            cert.verify(cert.getPublicKey());
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private static Set<TrustAnchor> systemTrustAnchors() throws Exception {
        Set<TrustAnchor> anchors = fromDefaultTrustManagers();
        if (!anchors.isEmpty()) {
            return anchors;
        }
        // Fallback for environments where TrustManagerFactory has no default store (rare).
        String type = KeyStore.getDefaultType();
        Path[] candidates = new Path[]{
                Path.of(System.getProperty("java.home"), "lib", "security", "cacerts"),
                Path.of(System.getProperty("java.home"), "lib", "security", "jssecacerts")
        };
        char[] password = "changeit".toCharArray();
        for (Path path : candidates) {
            if (!Files.isRegularFile(path)) {
                continue;
            }
            KeyStore ks = KeyStore.getInstance(type);
            try (InputStream in = Files.newInputStream(path)) {
                ks.load(in, password);
            }
            Enumeration<String> aliases = ks.aliases();
            while (aliases.hasMoreElements()) {
                String alias = aliases.nextElement();
                if (ks.isCertificateEntry(alias)) {
                    java.security.cert.Certificate cert = ks.getCertificate(alias);
                    if (cert instanceof X509Certificate x509Cert) {
                        anchors.add(new TrustAnchor(x509Cert, null));
                    }
                }
            }
            if (!anchors.isEmpty()) {
                return anchors;
            }
        }
        return anchors;
    }

    private static Set<TrustAnchor> fromDefaultTrustManagers() {
        Set<TrustAnchor> anchors = new HashSet<>();
        try {
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init((KeyStore) null);
            for (TrustManager manager : factory.getTrustManagers()) {
                if (!(manager instanceof X509TrustManager)) {
                    continue;
                }
                for (X509Certificate cert : ((X509TrustManager) manager).getAcceptedIssuers()) {
                    if (cert != null) {
                        anchors.add(new TrustAnchor(cert, null));
                    }
                }
            }
        } catch (Exception ignored) {
            // Fall through to cacerts file lookup.
        }
        return anchors;
    }

    private static List<String> collectNames(X509Certificate cert) throws Exception {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        Collection<List<?>> sans = cert.getSubjectAlternativeNames();
        if (sans != null) {
            for (List<?> san : sans) {
                String presented = presentedName(san);
                if (presented != null) {
                    names.add(presented);
                }
            }
        }
        String cn = commonName(cert);
        if (cn != null) {
            names.add(cn);
        }
        return new ArrayList<>(names);
    }

    private static String presentedName(List<?> san) {
        if (san == null || san.size() < 2 || !(san.get(0) instanceof Number) || san.get(1) == null) {
            return null;
        }
        int type = ((Number) san.get(0)).intValue();
        Object value = san.get(1);
        if (type == SAN_DNS && value instanceof String dns) {
            return dns.isBlank() ? null : dns.trim();
        }
        if (type == SAN_IP) {
            if (value instanceof String text && !text.isBlank()) {
                return text.trim();
            }
            return ipText(value);
        }
        return null;
    }

    private static byte[] ipBytes(Object value) {
        if (value instanceof byte[] raw && (raw.length == 4 || raw.length == 16)) {
            return raw;
        }
        return null;
    }

    private static String ipText(Object value) {
        byte[] bytes = ipBytes(value);
        if (bytes == null) {
            return null;
        }
        try {
            return InetAddress.getByAddress(bytes).getHostAddress();
        } catch (Exception ex) {
            return null;
        }
    }

    private static String commonName(X509Certificate cert) {
        String dn = cert.getSubjectX500Principal().getName();
        for (String part : dn.split(",")) {
            String trimmed = part.trim();
            if (trimmed.regionMatches(true, 0, "CN=", 0, 3)) {
                return trimmed.substring(3).trim();
            }
        }
        return null;
    }

    public record ValidatedTls(TlsStatus status, SslContext context) {
    }
}
