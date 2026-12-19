package io.github.connellite.proxy.proxy.outbound.tls;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static io.github.connellite.proxy.proxy.outbound.tls.ClientHelloFixture.clientHelloRecord;
import static org.assertj.core.api.Assertions.assertThat;

class TlsRecordSplitterTest {

    private static final String HOST = "example.com";

    @Test
    void sniOffsetsForEveryMode() {
        ByteBuf fragment = Unpooled.wrappedBuffer(fragment(clientHelloRecord(HOST)));
        int[] sni = TlsRecordSplitter.findSni(fragment);
        assertThat(sni).isNotNull();
        int start = sni[0];
        assertThat(sni[1]).isEqualTo(HOST.length());
        Random random = new Random(1);

        assertThat(TlsRecordSplitter.splitOffset(fragment, ClientHelloSplitMode.BEFORE_SNI, 1, random)).isEqualTo(start);
        assertThat(TlsRecordSplitter.splitOffset(fragment, ClientHelloSplitMode.AFTER_SNI, 1, random))
                .isEqualTo(start + HOST.length());
        assertThat(TlsRecordSplitter.splitOffset(fragment, ClientHelloSplitMode.MIDDLE_SNI, 1, random))
                .isEqualTo(start + HOST.length() / 2);
        for (int i = 0; i < 50; i++) {
            assertThat(TlsRecordSplitter.splitOffset(fragment, ClientHelloSplitMode.RANDOM_SNI, 1, random))
                    .isGreaterThan(start).isLessThan(start + HOST.length());
        }
        fragment.release();
    }

    @Test
    void malformedServerNameIsNotUsed() {
        byte[] good = fragment(clientHelloRecord(HOST));
        ByteBuf probe = Unpooled.wrappedBuffer(good);
        int start = TlsRecordSplitter.findSni(probe)[0];
        probe.release();

        byte[] badListLength = good.clone();
        badListLength[start - 4]++;
        byte[] nameTooLong = good.clone();
        nameTooLong[start - 1]++;

        for (byte[] bad : new byte[][] {badListLength, nameTooLong}) {
            ByteBuf fragment = Unpooled.wrappedBuffer(bad);
            assertThat(TlsRecordSplitter.findSni(fragment)).isNull();
            fragment.release();
        }
    }

    private static byte[] fragment(byte[] record) {
        return Arrays.copyOfRange(record, TlsRecordSplitter.RECORD_HEADER, record.length);
    }
}
