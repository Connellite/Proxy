package io.github.connellite.proxy.proxy.outbound.upstream;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.UpstreamSnapshot;
import io.github.connellite.proxy.model.UpstreamProxyType;
import io.github.connellite.proxy.proxy.outbound.OutboundRoute;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.handler.ssl.JdkSslContext;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.net.ServerSocketFactory;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class UpstreamHandlersTest {

    @ParameterizedTest
    @CsvSource({"HTTP,true", "HTTP,false", "HTTPS,true", "HTTPS,false", "SOCKS5,true", "SOCKS5,false"})
    void handshakeCompletesOnce(UpstreamProxyType type, boolean success) throws Exception {
        SelfSignedCertificate cert = type == UpstreamProxyType.HTTPS ? new SelfSignedCertificate("localhost") : null;
        NioEventLoopGroup group = new NioEventLoopGroup(1);
        TunnelCallback callback = mock(TunnelCallback.class);
        try (ServerSocket listener = serverFactory(cert).createServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            listener.setSoTimeout(5000);
            UpstreamSnapshot proxy = new UpstreamSnapshot(1, type, "localhost", listener.getLocalPort(), null, null);
            SslContext ssl = cert == null ? null : SslContextBuilder.forClient().sslProvider(SslProvider.JDK)
                    .trustManager(cert.certificate()).build();
            AppSettings settings = new AppSettings();
            ChannelHandler handler = type == UpstreamProxyType.SOCKS5
                    ? UpstreamHandlers.socks5(proxy, "192.0.2.1", 443, callback, settings)
                    : UpstreamHandlers.http(proxy, "192.0.2.1:443", callback, settings, ssl);
            Channel client = OutboundRoute.tcp(group).handler(handler).connect(listener.getLocalSocketAddress())
                    .sync().channel();
            try (Socket peer = listener.accept()) {
                peer.setSoTimeout(5000);
                if (type == UpstreamProxyType.SOCKS5) {
                    socksReply(peer, success);
                } else {
                    httpReply(peer, success);
                }
                if (success) {
                    verify(callback, timeout(5000)).onSuccess(client);
                } else {
                    verify(callback, timeout(5000)).onFailure(any(Throwable.class));
                }
            } finally {
                client.close().sync();
            }
        } finally {
            group.shutdownGracefully(0, 5, TimeUnit.SECONDS).sync();
            if (cert != null) {
                cert.delete();
            }
        }
        verifyNoMoreInteractions(callback);
    }

    private static ServerSocketFactory serverFactory(SelfSignedCertificate cert) throws Exception {
        if (cert == null) {
            return ServerSocketFactory.getDefault();
        }
        JdkSslContext server = (JdkSslContext) SslContextBuilder.forServer(cert.certificate(), cert.privateKey())
                .sslProvider(SslProvider.JDK).build();
        return server.context().getServerSocketFactory();
    }

    private static void socksReply(Socket peer, boolean success) throws Exception {
        assertThat(peer.getInputStream().readNBytes(3)).containsExactly(5, 1, 0);
        peer.getOutputStream().write(new byte[]{5, 0});
        assertThat(peer.getInputStream().readNBytes(10))
                .isEqualTo(new byte[]{5, 1, 0, 1, (byte) 192, 0, 2, 1, 1, (byte) 187});
        peer.getOutputStream().write(new byte[]{5, (byte) (success ? 0 : 5), 0, 1, 127, 0, 0, 1, 0, 0});
    }

    private static void httpReply(Socket peer, boolean success) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(peer.getInputStream(), StandardCharsets.US_ASCII));
        assertThat(reader.readLine()).isEqualTo("CONNECT 192.0.2.1:443 HTTP/1.1");
        String header;
        do {
            header = reader.readLine();
            assertThat(header).isNotNull();
        } while (!header.isEmpty());
        String status = success ? "200 OK" : "403 Forbidden";
        peer.getOutputStream().write(("HTTP/1.1 " + status + "\r\nContent-Length: 0\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
    }
}
