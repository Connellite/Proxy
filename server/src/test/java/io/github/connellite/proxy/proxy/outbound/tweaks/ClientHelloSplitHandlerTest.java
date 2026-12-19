package io.github.connellite.proxy.proxy.outbound.tweaks;

import io.github.connellite.proxy.proxy.outbound.tls.ClientHelloSplitMode;
import io.github.connellite.proxy.proxy.outbound.tls.TlsRecordSplitter;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static io.github.connellite.proxy.proxy.outbound.tls.ClientHelloFixture.clientHelloRecord;
import static org.assertj.core.api.Assertions.assertThat;

class ClientHelloSplitHandlerTest {

    private static final String HOST = "example.com";

    @Test
    void fixedPositionCutsRecordAndKeepsHandshakeBytes() {
        byte[] record = clientHelloRecord(HOST);
        byte[] out = writeThrough(new ClientHelloSplitHandler(ClientHelloSplitMode.FIXED, 1, true), record);

        assertThat(out).hasSize(record.length + TlsRecordSplitter.RECORD_HEADER);
        assertThat(recordLengthAt(out, 0)).isEqualTo(1);
        assertThat(joinFragments(out)).isEqualTo(fragment(record));
        assertThat(out[0]).isEqualTo((byte) 22);
        assertThat(out[TlsRecordSplitter.RECORD_HEADER + 1]).isEqualTo((byte) 22);
    }

    @Test
    void beforeSniPutsWholeHostInSecondRecord() {
        byte[] record = clientHelloRecord(HOST);
        byte[] out = writeThrough(new ClientHelloSplitHandler(ClientHelloSplitMode.BEFORE_SNI, 1, true), record);

        int firstLength = recordLengthAt(out, 0);
        String first = new String(out, TlsRecordSplitter.RECORD_HEADER, firstLength, StandardCharsets.ISO_8859_1);
        int secondAt = TlsRecordSplitter.RECORD_HEADER + firstLength;
        String second = new String(out, secondAt + TlsRecordSplitter.RECORD_HEADER, recordLengthAt(out, secondAt),
                StandardCharsets.ISO_8859_1);

        assertThat(first).doesNotContain(HOST);
        assertThat(second).startsWith(HOST);
        assertThat(joinFragments(out)).isEqualTo(fragment(record));
    }

    @Test
    void recordWithoutSniStaysWhole() {
        byte[] record = clientHelloRecord(null);
        byte[] out = writeThrough(new ClientHelloSplitHandler(ClientHelloSplitMode.BEFORE_SNI, 1, true), record);

        assertThat(out).isEqualTo(record);
    }

    @Test
    void positionPastRecordStaysWhole() {
        byte[] record = clientHelloRecord(HOST);
        byte[] out = writeThrough(new ClientHelloSplitHandler(ClientHelloSplitMode.FIXED, 1500, true), record);

        assertThat(out).isEqualTo(record);
    }

    @Test
    void plainWritesBeforeArmDoNotUseTheCut() {
        EmbeddedChannel channel = new EmbeddedChannel(new ClientHelloSplitHandler(ClientHelloSplitMode.FIXED, 1, false));
        byte[] connect = "CONNECT example.com:443 HTTP/1.1\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
        byte[] socks = {0x05, 0x01, 0x00};

        assertThat(writeAndRead(channel, connect)).isEqualTo(connect);
        assertThat(writeAndRead(channel, socks)).isEqualTo(socks);
        ClientHelloSplitHandler.arm(channel.pipeline());
        byte[] record = clientHelloRecord(HOST);
        byte[] out = writeAndRead(channel, record);

        assertThat(out).hasSize(record.length + TlsRecordSplitter.RECORD_HEADER);
        channel.finishAndReleaseAll();
    }

    @Test
    void firstWriteAfterArmThatIsNotTlsEndsTheAttempt() {
        EmbeddedChannel channel = new EmbeddedChannel(new ClientHelloSplitHandler(ClientHelloSplitMode.FIXED, 1, false));
        ClientHelloSplitHandler.arm(channel.pipeline());
        byte[] get = "GET / HTTP/1.1\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
        byte[] record = clientHelloRecord(HOST);

        assertThat(writeAndRead(channel, get)).isEqualTo(get);
        assertThat(writeAndRead(channel, record)).isEqualTo(record);
        channel.finishAndReleaseAll();
    }

    @Test
    void recordSpreadOverWritesIsCollectedFirst() {
        EmbeddedChannel channel = new EmbeddedChannel(new ClientHelloSplitHandler(ClientHelloSplitMode.BEFORE_SNI, 1, true));
        byte[] record = clientHelloRecord(HOST);
        int half = 20;

        channel.writeOutbound(Unpooled.wrappedBuffer(record, 0, half));
        assertThat((Object) channel.readOutbound()).isNull();
        byte[] out = writeAndRead(channel, Arrays.copyOfRange(record, half, record.length));

        assertThat(joinFragments(out)).isEqualTo(fragment(record));
        assertThat(out).hasSize(record.length + TlsRecordSplitter.RECORD_HEADER);
        channel.finishAndReleaseAll();
    }

    @Test
    void bytesAfterTheRecordFollowUnchanged() {
        byte[] record = clientHelloRecord(HOST);
        byte[] tail = {20, 3, 3, 0, 1, 1};
        byte[] in = new byte[record.length + tail.length];
        System.arraycopy(record, 0, in, 0, record.length);
        System.arraycopy(tail, 0, in, record.length, tail.length);

        byte[] out = writeThrough(new ClientHelloSplitHandler(ClientHelloSplitMode.FIXED, 1, true), in);

        assertThat(out).hasSize(in.length + TlsRecordSplitter.RECORD_HEADER);
        byte[] outTail = Arrays.copyOfRange(out, out.length - tail.length, out.length);
        assertThat(outTail).isEqualTo(tail);
    }

    @Test
    void cutsTls13ClientHelloWrittenBySslHandler() throws Exception {
        SslContext context = SslContextBuilder.forClient().protocols("TLSv1.3").build();
        EmbeddedChannel channel = new EmbeddedChannel();
        channel.pipeline().addLast(new ClientHelloSplitHandler(ClientHelloSplitMode.BEFORE_SNI, 1, true));
        channel.pipeline().addLast(context.newHandler(channel.alloc(), HOST, 443));
        channel.runPendingTasks();

        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        ByteBuf buf;
        while ((buf = channel.readOutbound()) != null) {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            buf.release();
            wire.writeBytes(bytes);
        }
        channel.finishAndReleaseAll();
        byte[] out = wire.toByteArray();

        int firstLength = recordLengthAt(out, 0);
        int secondAt = TlsRecordSplitter.RECORD_HEADER + firstLength;
        assertThat(out[0]).isEqualTo((byte) 22);
        assertThat(out[secondAt]).isEqualTo((byte) 22);
        assertThat(new String(out, secondAt + TlsRecordSplitter.RECORD_HEADER, HOST.length(),
                StandardCharsets.ISO_8859_1)).isEqualTo(HOST);
        byte[] hello = joinFragments(out);
        assertThat(hello[0]).isEqualTo((byte) 1);
        int helloLength = ((hello[1] & 0xff) << 16) | ((hello[2] & 0xff) << 8) | (hello[3] & 0xff);
        assertThat(hello).hasSize(4 + helloLength);
    }

    @Test
    void otherHandshakeMessageIsNotHeld() {
        byte[] serverHelloStart = {22, 3, 3, 0, 40, 2, 0, 0};
        byte[] out = writeThrough(new ClientHelloSplitHandler(ClientHelloSplitMode.FIXED, 1, true), serverHelloStart);

        assertThat(out).isEqualTo(serverHelloStart);
    }

    @Test
    void heldBytesGoOutBeforeANonBufferWrite() {
        EmbeddedChannel channel = new EmbeddedChannel(new ClientHelloSplitHandler(ClientHelloSplitMode.FIXED, 1, true));
        byte[] record = clientHelloRecord(HOST);
        Object marker = new Object();

        channel.writeOutbound(Unpooled.wrappedBuffer(record, 0, 20));
        channel.writeOutbound(marker);

        ByteBuf held = channel.readOutbound();
        assertThat(held.readableBytes()).isEqualTo(20);
        held.release();
        assertThat((Object) channel.readOutbound()).isSameAs(marker);
        channel.finishAndReleaseAll();
    }

    private static byte[] writeThrough(ClientHelloSplitHandler handler, byte[] data) {
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        byte[] out = writeAndRead(channel, data);
        channel.finishAndReleaseAll();
        return out;
    }

    private static byte[] writeAndRead(EmbeddedChannel channel, byte[] data) {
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

    private static int recordLengthAt(byte[] data, int at) {
        return ((data[at + 3] & 0xff) << 8) | (data[at + 4] & 0xff);
    }

    private static byte[] joinFragments(byte[] records) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int at = 0;
        while (at < records.length) {
            int length = recordLengthAt(records, at);
            out.write(records, at + TlsRecordSplitter.RECORD_HEADER, length);
            at += TlsRecordSplitter.RECORD_HEADER + length;
        }
        return out.toByteArray();
    }

    private static byte[] fragment(byte[] record) {
        return Arrays.copyOfRange(record, TlsRecordSplitter.RECORD_HEADER, record.length);
    }
}
