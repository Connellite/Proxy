package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.service.ProxyAllowCatalog;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.security.KeyStore;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebProxyRestartTest {
    @Test
    void restartOnSamePortChangesCertificateAndInvalidatesSessions() throws Exception {
        var settings = new AppSettings();
        settings.setWebProxyBindHost("127.0.0.1");
        settings.setWebProxyServerName("localhost");
        settings.setWebProxyCustomCertificate(true);
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName(settings.getWebProxyBindHost()))) {
            settings.setWebProxyPort(socket.getLocalPort());
        }
        var origin = URI.create("https://localhost:" + settings.getWebProxyPort());
        var auth = mock(ProxyAuthService.class);
        var user = new AuthenticatedSession("id", "reader", -1, -1, -1, Set.of());
        when(auth.authenticateWebProxy("reader", "pass")).thenReturn(Optional.of(user));
        var runtime = new WebProxyRuntime(auth, null, new ProxyAllowCatalog(null, null), null);
        var first = new SelfSignedCertificate("localhost");
        var second = new SelfSignedCertificate("localhost");
        try {
            String cookie = null;
            for (boolean encrypted : new boolean[]{false, true, false}) {
                var cert = encrypted ? second : first;
                settings.setWebProxyCertificateChain(Files.readString(cert.certificate().toPath()));
                settings.setWebProxyPrivateKey(Files.readString(cert.privateKey().toPath()));
                settings.setWebProxyWispTlsEnabled(encrypted);
                runtime.start(settings);
                HttpClient client = clientTrusting(cert);
                if (cookie != null) {
                    assertEquals(401, config(client, origin, cookie).statusCode());
                }
                var login = HttpRequest.newBuilder(origin.resolve("/login"))
                        .timeout(Duration.ofSeconds(5))
                        .header("Origin", origin.toString())
                        .POST(HttpRequest.BodyPublishers.ofString("username=reader&password=pass"))
                        .build();
                var response = client.send(login, HttpResponse.BodyHandlers.discarding());
                assertEquals(303, response.statusCode());
                cookie = response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
                var config = config(client, origin, cookie);
                assertEquals(200, config.statusCode());
                assertEquals(encrypted ? compact(settings.getWebProxyCertificateChain()) : "", compact(config.body()));
            }
            settings.setWebProxyWispTlsEnabled(true);
            settings.setWebProxyPrivateKey(Files.readString(second.privateKey().toPath()));
            assertThrows(IllegalArgumentException.class, () -> runtime.start(settings));
            assertFalse(runtime.isRunning());
        } finally {
            runtime.stop();
            first.delete();
            second.delete();
        }
    }

    private static String compact(String pem) {
        return pem.replaceAll("\\s", "");
    }

    private static HttpResponse<String> config(HttpClient client, URI origin, String cookie) throws Exception {
        var request = HttpRequest.newBuilder(origin.resolve("/config"))
                .timeout(Duration.ofSeconds(5))
                .header("Cookie", cookie)
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpClient clientTrusting(SelfSignedCertificate cert) throws Exception {
        var store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null);
        store.setCertificateEntry("localhost", cert.cert());
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(store);
        var tls = SSLContext.getInstance("TLS");
        tls.init(null, trust.getTrustManagers(), null);
        return HttpClient.newBuilder().sslContext(tls).connectTimeout(Duration.ofSeconds(5)).build();
    }
}
