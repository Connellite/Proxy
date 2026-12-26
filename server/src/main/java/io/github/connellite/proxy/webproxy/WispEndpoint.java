package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.codec.MessageToMessageCodec;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslHandshakeCompletionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
@RequiredArgsConstructor
final class WispEndpoint extends SimpleChannelInboundHandler<ByteBuf> {
    private final OutboundConnector connector;
    private final ProxyMetrics metrics;
    private final String script;
    private WispSession session;

    @RequiredArgsConstructor
    static final class Upgrade extends ChannelInboundHandlerAdapter {
        private final SslContext inner;

        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object event) {
            if (event instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
                ctx.pipeline().addBefore("endpoint", "binary", new BinaryTransport());
                if (inner != null) {
                    ctx.pipeline().addBefore("endpoint", "inner", inner.newHandler(ctx.alloc()));
                    ctx.pipeline().addBefore("endpoint", "split", new LengthFieldBasedFrameDecoder(1048576, 0, 4, 0, 4));
                    ctx.pipeline().addBefore("endpoint", "length", new LengthFieldPrepender(4));
                    return;
                }
                ctx.fireUserEventTriggered(event);
            }
        }
    }

    private static class BinaryTransport extends MessageToMessageCodec<BinaryWebSocketFrame, ByteBuf> {
        @Override
        protected void encode(ChannelHandlerContext ctx, ByteBuf data, List<Object> out) {
            out.add(new BinaryWebSocketFrame(data.retain()));
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, BinaryWebSocketFrame frame, List<Object> out) {
            out.add(frame.content().retain());
        }
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object event) {
        if (event instanceof WebSocketServerProtocolHandler.HandshakeComplete
                || event instanceof SslHandshakeCompletionEvent done && done.isSuccess()) {
            session = new WispSession(ctx, metrics, connector, script);
        }
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) {
        if (session == null || !metrics.allowMoreTraffic(ctx.channel().attr(WebProxyHttp.USER).get())) {
            ctx.close();
            return;
        }
        byte[] data = new byte[msg.readableBytes()];
        msg.readBytes(data);
        session.receive(data);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        if (session != null) session.close();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.debug("Closing Web Proxy channel", cause);
        ctx.close();
    }
}
