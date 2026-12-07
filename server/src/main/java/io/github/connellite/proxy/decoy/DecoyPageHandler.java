package io.github.connellite.proxy.decoy;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import lombok.RequiredArgsConstructor;

/**
 * Writes the decoy response for a channel marked by {@link DecoyAllowHandler}. Other channels
 * keep going to the proxy handler.
 */
@RequiredArgsConstructor
public final class DecoyPageHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private final DecoySite site;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        if (!Boolean.TRUE.equals(ctx.channel().attr(DecoyAllowHandler.DECOY).get())) {
            ctx.fireChannelRead(request.retain());
            return;
        }
        DecoyAnswer answer = site.answer(request.method(), request.uri());
        HttpResponseStatus status = answer.status() == null ? HttpResponseStatus.OK : answer.status();
        byte[] body = answer.body() == null ? new byte[0] : answer.body();
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, status, Unpooled.wrappedBuffer(body));
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, answer.contentType());
        response.headers().set(HttpHeaderNames.CONTENT_LENGTH, body.length);
        response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }
}
