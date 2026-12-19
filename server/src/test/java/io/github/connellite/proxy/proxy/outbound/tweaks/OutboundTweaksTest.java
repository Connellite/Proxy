package io.github.connellite.proxy.proxy.outbound.tweaks;

import io.github.connellite.proxy.proxy.outbound.tls.ClientHelloFixture;
import io.github.connellite.proxy.proxy.outbound.tls.ClientHelloSplitMode;
import io.github.connellite.proxy.proxy.outbound.tls.TlsRecordSplitter;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class OutboundTweaksTest {

    @Test
    void httpsUsesTheUpstreamCutAndArmsIt() {
        OutboundTweaks tweaks = new OutboundTweaks(
                true, ClientHelloSplitMode.BEFORE_SNI, 40,
                true, ClientHelloSplitMode.FIXED, 1,
                false);
        EmbeddedChannel channel = new EmbeddedChannel();
        tweaks.install(channel.pipeline(), true);

        byte[] record = ClientHelloFixture.clientHelloRecord("example.com");
        byte[] out = write(channel, record);

        assertThat(recordLengthAt(out)).isEqualTo(1);
        assertThat(out).hasSize(record.length + TlsRecordSplitter.RECORD_HEADER);
        channel.finishAndReleaseAll();
    }

    @Test
    void cleartextUpstreamUsesTheTunnelCutUnarmed() {
        OutboundTweaks tweaks = new OutboundTweaks(
                true, ClientHelloSplitMode.FIXED, 2,
                true, ClientHelloSplitMode.FIXED, 1,
                false);
        EmbeddedChannel channel = new EmbeddedChannel();
        tweaks.install(channel.pipeline(), false);
        byte[] plain = "GET / HTTP/1.1\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);

        assertThat(write(channel, plain)).isEqualTo(plain);
        byte[] record = ClientHelloFixture.clientHelloRecord("example.com");
        byte[] out = write(channel, record);

        assertThat(recordLengthAt(out)).isEqualTo(2);
        assertThat(out).hasSize(record.length + TlsRecordSplitter.RECORD_HEADER);
        channel.finishAndReleaseAll();
    }

    @Test
    void skipsTheCutThatDoesNotApplyToThisSocket() {
        OutboundTweaks tunnelOnly = new OutboundTweaks(
                true, ClientHelloSplitMode.FIXED, 1,
                false, ClientHelloSplitMode.FIXED, 1,
                false);
        OutboundTweaks upstreamOnly = new OutboundTweaks(
                false, ClientHelloSplitMode.FIXED, 1,
                true, ClientHelloSplitMode.FIXED, 1,
                false);
        EmbeddedChannel https = new EmbeddedChannel();
        EmbeddedChannel clear = new EmbeddedChannel();
        tunnelOnly.install(https.pipeline(), true);
        upstreamOnly.install(clear.pipeline(), false);

        assertThat(https.pipeline().get(ClientHelloSplitHandler.class)).isNull();
        assertThat(clear.pipeline().get(ClientHelloSplitHandler.class)).isNull();
        https.finishAndReleaseAll();
        clear.finishAndReleaseAll();
    }

    private static byte[] write(EmbeddedChannel channel, byte[] data) {
        channel.writeOutbound(Unpooled.wrappedBuffer(data));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteBuf buf;
        while ((buf = channel.readOutbound()) != null) {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            buf.release();
            out.writeBytes(bytes);
        }
        return out.toByteArray();
    }

    private static int recordLengthAt(byte[] data) {
        return ((data[3] & 0xff) << 8) | (data[4] & 0xff);
    }
}
