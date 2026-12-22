package io.github.connellite.proxy.site;

import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.util.AllowNetworks;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.function.BiConsumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SiteServerTest {

    private static final String NAME = "app.example.com";

    private SelfSignedCertificate certificate;
    private SslContext context;
    private ServerSocket upstream;
    private SiteServer server;
    private int port;
    private volatile Site site;

    @BeforeEach
    void setUp() throws Exception {
        certificate = new SelfSignedCertificate(NAME);
        context = SslContextBuilder.forServer(certificate.certificate(), certificate.privateKey()).build();
        upstream = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        SiteCatalog catalog = new SiteCatalog(null, null, null, null, null) {
            @Override
            public Site site(String hostname) {
                Site current = site;
                return current != null && current.name().equals(hostname) ? current : null;
            }
        };
        server = new SiteServer(catalog, new ProxyProperties());
        try (ServerSocket probe = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = probe.getLocalPort();
        }
        server.start("127.0.0.1", port);
    }

    @AfterEach
    void tearDown() throws Exception {
        server.stop();
        upstream.close();
        certificate.delete();
    }

    @Test
    void sendsTheUpstreamNameAndReplacesClientForwardingHeaders() throws Exception {
        site = site(AllowNetworks.everyone(), SiteHeaders.defaults());
        serveOnce((request, out) -> {
            byte[] body = request.getBytes(StandardCharsets.US_ASCII);
            write(out, "HTTP/1.1 200 OK\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n");
            writeBytes(out, body);
        });

        String response = exchange(NAME, "GET /path?q=1 HTTP/1.1\r\nHost: spoofed\r\n"
                + "Forwarded: host=spoofed\r\nX-Forwarded-Prefix: /spoofed\r\nX-Forwarded-Port: 9999\r\n"
                + "X-Forwarded-For: 203.0.113.9\r\nConnection: close\r\n\r\n");

        assertThat(response).startsWith("HTTP/1.1 200 OK");
        assertThat(response).contains("GET /path?q=1 HTTP/1.1");
        assertThat(response).containsIgnoringCase("host: 127.0.0.1:" + upstream.getLocalPort());
        assertThat(response).containsIgnoringCase("x-forwarded-for: 127.0.0.1");
        assertThat(response).doesNotContain("203.0.113.9");
        assertThat(response).containsIgnoringCase("x-real-ip: 127.0.0.1");
        assertThat(response).containsIgnoringCase("x-forwarded-proto: https");
        assertThat(response).containsIgnoringCase("x-forwarded-host: " + NAME + ":" + port);
        assertThat(response).containsIgnoringCase("x-forwarded-port: " + port);
        assertThat(response).doesNotContain("spoofed");
    }

    @Test
    void emptyValueRemovesTheClientHeader() throws Exception {
        site = site(AllowNetworks.everyone(), List.of(
                new SiteHeaders.Rule("X-Forwarded-For", ""),
                new SiteHeaders.Rule("X-Request-Id", "site")));
        serveOnce((request, out) -> {
            byte[] body = request.getBytes(StandardCharsets.US_ASCII);
            write(out, "HTTP/1.1 200 OK\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n");
            writeBytes(out, body);
        });

        String response = exchange(NAME, "GET / HTTP/1.1\r\nHost: " + NAME + "\r\n"
                + "X-Forwarded-For: 203.0.113.9\r\nConnection: close\r\n\r\n");

        assertThat(response).doesNotContain("203.0.113.9");
        assertThat(response).doesNotContainIgnoringCase("x-forwarded-for:");
        assertThat(response).containsIgnoringCase("x-request-id: site");
    }

    @Test
    void removedDefaultDoesNotTrustClientForwardingHeaders() throws Exception {
        site = site(AllowNetworks.everyone(), List.of(new SiteHeaders.Rule("X-Forwarded-Proto", SiteHeaders.SCHEME)));
        serveOnce((request, out) -> {
            byte[] body = request.getBytes(StandardCharsets.US_ASCII);
            write(out, "HTTP/1.1 200 OK\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n");
            writeBytes(out, body);
        });

        String response = exchange(NAME, "GET / HTTP/1.1\r\nHost: " + NAME + "\r\n"
                + "X-Forwarded-For: 203.0.113.9\r\nConnection: close\r\n\r\n");

        assertThat(response).doesNotContainIgnoringCase("x-forwarded-for:");
        assertThat(response).doesNotContainIgnoringCase("x-real-ip");
    }

    @Test
    void rewritesOnlyMatchingRedirectsWhenEnabled() throws Exception {
        String suffix = "/twinby/login?next=%2Fa%26b#part";
        String origin = "http://127.0.0.1:" + upstream.getLocalPort();
        site = site(AllowNetworks.everyone(), SiteHeaders.defaults());
        checkRedirect(origin + suffix, origin + suffix);
        site = new Site(1L, NAME, "127.0.0.1", upstream.getLocalPort(), true,
                AllowNetworks.everyone(), SiteHeaders.defaults(), context);
        checkRedirect(origin + suffix, "https://" + NAME + ":" + port + suffix);
        checkRedirect(suffix, suffix);
        checkRedirect("https://example.org/", "https://example.org/");
        checkRedirect("http://127.0.0.1:1/", "http://127.0.0.1:1/");
    }

    private void checkRedirect(String location, String expected) throws Exception {
        serveOnce((request, out) -> write(out, "HTTP/1.1 302 Found\r\nLocation: " + location
                + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"));
        String response = exchange(NAME, "GET / HTTP/1.1\r\nHost: spoofed\r\nConnection: close\r\n\r\n");
        assertThat(response).startsWith("HTTP/1.1 302").containsIgnoringCase("location: " + expected + "\r\n");
    }

    @Test
    void unknownNameEndsTheHandshake() {
        site = site(AllowNetworks.everyone(), SiteHeaders.defaults());

        assertThatThrownBy(() -> exchange("other.example.com", "GET / HTTP/1.1\r\n\r\n"))
                .isInstanceOf(IOException.class);
    }

    @Test
    void clientOutsideTheNetworksIsClosedBeforeTheCertificate() {
        site = site(AllowNetworks.parseAll(List.of("10.0.0.0/8")), SiteHeaders.defaults());

        assertThatThrownBy(() -> exchange(NAME, "GET / HTTP/1.1\r\n\r\n"))
                .isInstanceOf(IOException.class);
    }

    @Test
    void switchingProtocolsCopiesBytesBothWays() throws Exception {
        site = site(AllowNetworks.everyone(), SiteHeaders.defaults());
        serveOnce((request, out) -> {
            write(out, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Accept: test\r\n\r\nhello");
        }, true);

        try (SSLSocket socket = open(NAME)) {
            OutputStream out = socket.getOutputStream();
            InputStream in = socket.getInputStream();
            out.write(("GET /ws HTTP/1.1\r\nHost: " + NAME + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Key: dGVzdA==\r\nSec-WebSocket-Version: 13\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String head = readUntil(in, "hello");
            assertThat(head).startsWith("HTTP/1.1 101");

            out.write("ping".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            assertThat(readUntil(in, "ping")).endsWith("ping");
        }
    }

    private Site site(AllowNetworks allow, List<SiteHeaders.Rule> headers) {
        return new Site(1L, NAME, "127.0.0.1", upstream.getLocalPort(), false, allow, headers, context);
    }

    private void serveOnce(BiConsumer<String, OutputStream> respond) {
        serveOnce(respond, false);
    }

    /** One connection: reads the request head, answers, and with {@code echo} copies later bytes back. */
    private void serveOnce(BiConsumer<String, OutputStream> respond, boolean echo) {
        Thread thread = new Thread(() -> {
            try (Socket socket = upstream.accept()) {
                InputStream in = socket.getInputStream();
                OutputStream out = socket.getOutputStream();
                String request = readUntil(in, "\r\n\r\n");
                respond.accept(request, out);
                out.flush();
                if (echo) {
                    byte[] buffer = new byte[256];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                        out.flush();
                    }
                }
            } catch (IOException ignored) {
                // The test reports what the client saw.
            }
        }, "site-test-upstream");
        thread.setDaemon(true);
        thread.start();
    }

    private String exchange(String sni, String request) throws Exception {
        try (SSLSocket socket = open(sni)) {
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            ByteArrayOutputStream response = new ByteArrayOutputStream();
            socket.getInputStream().transferTo(response);
            return response.toString(StandardCharsets.US_ASCII);
        }
    }

    private SSLSocket open(String sni) throws Exception {
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(null, new TrustManager[]{new TrustAll()}, null);
        SSLSocket socket = (SSLSocket) tls.getSocketFactory().createSocket("127.0.0.1", port);
        socket.setSoTimeout(10_000);
        SSLParameters parameters = socket.getSSLParameters();
        parameters.setServerNames(List.of(new SNIHostName(sni)));
        socket.setSSLParameters(parameters);
        try {
            socket.startHandshake();
        } catch (SSLException ex) {
            socket.close();
            throw ex;
        }
        return socket;
    }

    private static String readUntil(InputStream in, String end) throws IOException {
        ByteArrayOutputStream read = new ByteArrayOutputStream();
        while (!read.toString(StandardCharsets.US_ASCII).endsWith(end)) {
            int next = in.read();
            if (next < 0) {
                break;
            }
            read.write(next);
        }
        return read.toString(StandardCharsets.US_ASCII);
    }

    private static void write(OutputStream out, String text) {
        writeBytes(out, text.getBytes(StandardCharsets.US_ASCII));
    }

    private static void writeBytes(OutputStream out, byte[] bytes) {
        try {
            out.write(bytes);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static final class TrustAll implements X509TrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
