package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.dto.AppSettings;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.*;

class WebProxyTlsTest {
    @ParameterizedTest
    @CsvSource({"RSA, 2048", "EC, 256", "EC, 384"})
    void wispNegotiatesTls13(String algorithm, int bits) throws Exception {
        var cert = new SelfSignedCertificate("localhost", algorithm, bits);
        try {
            var settings = new AppSettings();
            settings.setWebProxyServerName("localhost");
            settings.setWebProxyCustomCertificate(true);
            settings.setWebProxyCertificateChain(Files.readString(cert.certificate().toPath()));
            settings.setWebProxyPrivateKey(Files.readString(cert.privateKey().toPath()));
            settings.setWebProxyWispTlsEnabled(true);
            var server = WebProxyTls.create(settings).inner().newHandler(ByteBufAllocator.DEFAULT);
            assertArrayEquals(new String[]{"TLSv1.3"}, server.engine().getEnabledProtocols());
            var client = SslContextBuilder.forClient().sslProvider(SslProvider.JDK)
                    .trustManager(cert.cert()).protocols("TLSv1.3").build()
                    .newHandler(ByteBufAllocator.DEFAULT, "localhost", settings.getWebProxyPort());
            var serverChannel = new EmbeddedChannel(server);
            var clientChannel = new EmbeddedChannel(client);
            try {
                while (!clientChannel.outboundMessages().isEmpty()) {
                    transfer(clientChannel, serverChannel);
                    transfer(serverChannel, clientChannel);
                }
                assertTrue(client.handshakeFuture().isSuccess());
                assertTrue(server.handshakeFuture().isSuccess());
                assertEquals("TLSv1.3", server.engine().getSession().getProtocol());
            } finally {
                clientChannel.finishAndReleaseAll();
                serverChannel.finishAndReleaseAll();
            }
        } finally {
            cert.delete();
        }
    }

    private static void transfer(EmbeddedChannel from, EmbeddedChannel to) {
        ByteBuf record;
        while ((record = from.readOutbound()) != null) {
            to.writeInbound(record);
        }
    }
}
