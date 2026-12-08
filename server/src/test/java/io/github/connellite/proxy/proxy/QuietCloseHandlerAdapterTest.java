package io.github.connellite.proxy.proxy;

import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.TooLongFrameException;
import io.netty.handler.ssl.NotSslRecordException;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLProtocolException;
import java.net.ConnectException;
import java.net.SocketException;
import java.nio.channels.ClosedChannelException;

import static org.assertj.core.api.Assertions.assertThat;

class QuietCloseHandlerAdapterTest {

    @Test
    void peerResetsAndScannerProbesAreBenign() {
        assertThat(QuietCloseHandlerAdapter.isBenignClose(new SocketException("Connection reset"))).isTrue();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(new ClosedChannelException())).isTrue();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(new NotSslRecordException("not an SSL/TLS record"))).isTrue();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(
                new DecoderException(new NotSslRecordException("not an SSL/TLS record")))).isTrue();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(
                new DecoderException(new SSLHandshakeException("no cipher suites in common")))).isTrue();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(
                new DecoderException(new SSLProtocolException("Unexpected key_share extension")))).isTrue();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(
                new TooLongFrameException("Adjusted frame length exceeds 1048576"))).isTrue();
    }

    @Test
    void realFailuresStayVisible() {
        assertThat(QuietCloseHandlerAdapter.isBenignClose(new ConnectException("Connection refused"))).isFalse();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(new RuntimeException("boom"))).isFalse();
        assertThat(QuietCloseHandlerAdapter.isBenignClose(new DecoderException(new RuntimeException("boom")))).isFalse();
    }
}
