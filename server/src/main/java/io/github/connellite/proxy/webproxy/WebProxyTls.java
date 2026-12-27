package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.tls.BouncyCastle;
import io.github.connellite.proxy.tls.TlsCertificateValidator;
import io.github.connellite.proxy.tls.TlsService;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import org.bouncycastle.jsse.provider.BouncyCastleJsseProvider;

import javax.net.ssl.KeyManagerFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.Base64;

public record WebProxyTls(SslContext outer, SslContext inner, byte[] config) {

    private static boolean overlaps(String bind, int port, String other, int otherPort) {
        return port == otherPort && (bind.equals(other) || "0.0.0.0".equals(bind) || "0.0.0.0".equals(other));
    }

    public static WebProxyTls create(AppSettings settings) {
        String host = settings.getWebProxyServerName();
        int port = getPort(settings, host);
        String bind = settings.getWebProxyBindHost();
        if (settings.isHttpEnabled() && overlaps(bind, port, settings.getHttpBindHost(), settings.getHttpPort())
                || settings.isHttpsEnabled() && overlaps(bind, port, settings.getHttpsBindHost(), settings.getHttpsPort())
                || settings.isSocksEnabled() && overlaps(bind, port, settings.getSocksBindHost(), settings.getSocksPort())
                || settings.isSshEnabled() && overlaps(bind, port, settings.getSshBindHost(), settings.getSshPort())) {
            throw new IllegalArgumentException("Web Proxy address and port conflict with another listener");
        }
        if (settings.isWebProxyHttpTestMode()) {
            return new WebProxyTls(null, null, new byte[0]);
        }
        boolean custom = settings.isWebProxyCustomCertificate();
        try {
            byte[] pem = custom ? TlsService.readCertificateChain(settings.getWebProxyCertificateChain(), null)
                    : TlsService.readCertificateChain(settings.getHttpsCertificateChain(), settings.getHttpsCertificatePath());
            byte[] secret = custom ? TlsService.readPrivateKey(settings.getWebProxyPrivateKey(), null)
                    : TlsService.readPrivateKey(settings.getHttpsPrivateKey(), settings.getHttpsPrivateKeyPath());
            var chain = TlsCertificateValidator.parseCertificates(pem).toArray(X509Certificate[]::new);
            var key = TlsCertificateValidator.readPrivateKey(secret);
            if (chain.length == 0) throw new IllegalArgumentException("Missing Web Proxy certificate");
            for (int i = 0; i < chain.length; i++) {
                chain[i].checkValidity();
                if (i > 0) {
                    if (chain[i].getBasicConstraints() < 0
                            || !chain[i].getSubjectX500Principal().equals(chain[i - 1].getIssuerX500Principal())) {
                        throw new IllegalArgumentException("Invalid Web Proxy issuer or certificate order");
                    }
                    chain[i - 1].verify(chain[i].getPublicKey());
                }
            }
            if (!TlsCertificateValidator.nameMatches(chain[0], host)) {
                throw new IllegalArgumentException("Certificate does not cover Web Proxy hostname");
            }
            // Loading a key store alone does not establish that the leaf matches its private key.
            Signature proof = Signature.getInstance(switch (key.getAlgorithm()) {
                case "RSA" -> "SHA256withRSA";
                case "EC", "ECDSA" -> "SHA256withECDSA";
                default -> key.getAlgorithm();
            });
            proof.initSign(key);
            proof.update(pem);
            byte[] signed = proof.sign();
            proof.initVerify(chain[0]);
            proof.update(pem);
            if (!proof.verify(signed)) {
                throw new IllegalArgumentException("Web Proxy certificate and key do not match");
            }
            SslContext outer = SslContextBuilder.forServer(key, chain).sslProvider(SslProvider.JDK).build();
            if (!settings.isWebProxyWispTlsEnabled()) {
                return new WebProxyTls(outer, null, new byte[0]);
            }
            SslContext inner = createWispContext(key, chain);
            String leaf = "-----BEGIN CERTIFICATE-----\n"
                    + Base64.getMimeEncoder().encodeToString(chain[0].getEncoded()) + "\n-----END CERTIFICATE-----\n";
            return new WebProxyTls(outer, inner, leaf.getBytes(StandardCharsets.US_ASCII));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Web Proxy needs a valid certificate and matching key for " + host, ex);
        }
    }

    private static SslContext createWispContext(PrivateKey key, X509Certificate[] chain)
            throws GeneralSecurityException, IOException {
        // BCJSSE requests curve-specific EC keys for TLS 1.3 that SunX509 cannot select.
        var provider = new BouncyCastleJsseProvider(BouncyCastle.provider());
        var store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null, null);
        char[] password = new char[0];
        store.setKeyEntry("wisp", key, password, chain);
        var managers = KeyManagerFactory.getInstance("X.509", provider);
        managers.init(store, password);
        return SslContextBuilder.forServer(managers).sslProvider(SslProvider.JDK)
                .sslContextProvider(provider).protocols("TLSv1.3").build();
    }

    private static int getPort(AppSettings settings, String host) {
        int port = settings.getWebProxyPort();
        if (host == null || host.isBlank()) {
            if (!settings.isWebProxyHttpTestMode()) {
                throw new IllegalArgumentException("Enter a hostname or IP for HTTPS, or enable HTTP test mode");
            }
        } else if (host.length() > 253 || !host.matches("[A-Za-z0-9.-]+")
                || host.startsWith(".") || host.endsWith(".") || host.contains("..")) {
            throw new IllegalArgumentException("Enter only a hostname or IP, without a scheme, port or path");
        }
        if (port < 1 || port > 65535 || settings.getWebProxyBindHost() == null
                || settings.getWebProxyBindHost().isBlank()) {
            throw new IllegalArgumentException("Web Proxy requires a bind address and port (1–65535)");
        }
        return port;
    }
}
