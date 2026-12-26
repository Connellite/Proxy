package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.proxy.outbound.upstream.TunnelCallback;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebProxyWispTest {
    @Test
    void bundledServerBridgesBinaryDataWithoutReflectiveHostAccess() throws Exception {
        var client = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
        var upstream = new EmbeddedChannel();
        var user = new AuthenticatedSession("id", "reader", -1, -1, -1, Set.of());
        client.attr(WebProxyHttp.USER).set(user);
        var metrics = mock(ProxyMetrics.class);
        when(metrics.allowMoreTraffic(user)).thenReturn(true);
        var connector = mock(OutboundConnector.class);
        var script = new String(WebProxyAssets.read("webproxy/wisp/server.js"), StandardCharsets.UTF_8);
        try (var session = new WispSession(client.pipeline().firstContext(), metrics, connector, script)) {
            assertEquals(3, readPacket(client)[0]); // Initial Wisp CONTINUE
            String host = "93.184.216.34";
            byte[] address = host.getBytes(StandardCharsets.US_ASCII);
            byte[] connect = new byte[8 + address.length];
            connect[0] = 1; // CONNECT
            connect[1] = 1; // Stream 1
            connect[5] = 1; // TCP
            connect[6] = 80;
            System.arraycopy(address, 0, connect, 8, address.length);
            session.receive(connect);
            client.runPendingTasks();
            var callback = ArgumentCaptor.forClass(TunnelCallback.class);
            verify(connector).openTunnel(eq(client), eq(host), eq(80), callback.capture());
            callback.getValue().onSuccess(upstream);
            client.runPendingTasks();

            session.receive(new byte[]{2, 1, 0, 0, 0, 0, -1, 42});
            client.runPendingTasks();
            assertArrayEquals(new byte[]{0, -1, 42}, readPacket(upstream));

            upstream.writeInbound(Unpooled.wrappedBuffer(new byte[]{-128, 0, 1}));
            client.runPendingTasks();
            byte[] response = readPacket(client);
            if (response[0] == 3) {
                response = readPacket(client);
            }
            assertArrayEquals(new byte[]{2, 1, 0, 0, 0, -128, 0, 1}, response);
        } finally {
            client.finishAndReleaseAll();
            upstream.finishAndReleaseAll();
        }
    }

    private static byte[] readPacket(EmbeddedChannel channel) {
        ByteBuf packet = channel.readOutbound();
        assertNotNull(packet);
        try {
            byte[] bytes = new byte[packet.readableBytes()];
            packet.readBytes(bytes);
            return bytes;
        } finally {
            packet.release();
        }
    }
}
