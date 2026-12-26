package io.github.connellite.proxy.webproxy.wisp;

import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.proxy.outbound.upstream.TunnelCallback;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WispTcpStreamTest {
    private final EmbeddedChannel inbound = new EmbeddedChannel();
    private final EmbeddedChannel outbound = new EmbeddedChannel();
    private final OutboundConnector connector = mock(OutboundConnector.class);

    @AfterEach void cleanup() {
        inbound.finishAndReleaseAll();
        outbound.finishAndReleaseAll();
    }

    private TunnelCallback pendingConnection() {
        inbound.runPendingTasks();
        ArgumentCaptor<TunnelCallback> callback = ArgumentCaptor.forClass(TunnelCallback.class);
        verify(connector).openTunnel(eq(inbound), eq("example.test"), eq(443), callback.capture());
        return callback.getValue();
    }

    private WispTcpStream connect() {
        return new WispTcpStream(inbound, connector, "example.test", 443, (host,port) -> true);
    }

    @Test void rejectsBeforeOpeningTunnel() {
        assertThrows(IllegalArgumentException.class, () ->
                new WispTcpStream(inbound, connector, "example.test", 443, (host,port) -> false));
        verifyNoInteractions(connector);
    }

    @Test void lateConnectAfterStreamCloseReleasesChannel() {
        WispTcpStream stream = connect();
        TunnelCallback callback = pendingConnection();
        stream.close();
        inbound.runPendingTasks();
        callback.onSuccess(outbound);
        assertFalse(outbound.isOpen());
        assertTrue(stream.connected().isCompletedExceptionally());
    }

    @Test void propagatesConnectFailureWithoutRetry() {
        WispTcpStream stream = connect();
        pendingConnection().onFailure(new IOException("rejected"));
        assertTrue(stream.connected().isCompletedExceptionally());
        verifyNoMoreInteractions(connector);
    }

    @Test void preservesBytesBeforeEofAndReleasesBlockedRead() {
        WispTcpStream stream = connect();
        pendingConnection().onSuccess(outbound);
        outbound.writeInbound(Unpooled.wrappedBuffer(new byte[]{1,2,3}));
        outbound.close();
        var last = stream.receive();
        var eof = stream.receive();
        inbound.runPendingTasks();
        assertArrayEquals(new byte[]{1,2,3},last.join());
        assertNull(eof.join());
    }
}
