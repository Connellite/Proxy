package io.github.connellite.proxy.tunnel;

import lombok.experimental.UtilityClass;

import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

/**
 * SHA-256 of the leaf certificate DER, shown as colon-separated hex.
 * The client checks this instead of the certificate name, so the relay may be dialed by IP.
 */
@UtilityClass
public final class TunnelFingerprint {

    public static String of(X509Certificate certificate) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
            StringBuilder text = new StringBuilder(digest.length * 3 - 1);
            for (int i = 0; i < digest.length; i++) {
                if (i > 0) {
                    text.append(':');
                }
                text.append(Character.toUpperCase(Character.forDigit((digest[i] >> 4) & 0xF, 16)));
                text.append(Character.toUpperCase(Character.forDigit(digest[i] & 0xF, 16)));
            }
            return text.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 fingerprint digest is not available", ex);
        }
    }

    public static String compact(String fingerprint) {
        if (fingerprint == null) {
            return "";
        }
        return fingerprint.replace(":", "").replace(" ", "").trim().toUpperCase();
    }

    public static TrustManager trust(String expected) {
        String pin = compact(expected);
        return new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
                // The relay does not ask the station for a certificate.
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                if (chain == null || chain.length == 0) {
                    throw new CertificateException("relay certificate is missing");
                }
                if (!pin.equals(compact(of(chain[0])))) {
                    throw new CertificateException("relay certificate fingerprint does not match");
                }
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
    }
}
