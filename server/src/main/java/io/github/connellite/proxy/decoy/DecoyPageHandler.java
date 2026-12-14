package io.github.connellite.proxy.decoy;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes the decoy response for a channel marked by {@link DecoyAllowHandler}. Other channels
 * keep going to the proxy handler.
 */
@RequiredArgsConstructor
public final class DecoyPageHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private static final Logger ACCESS_LOG = LoggerFactory.getLogger(DecoyAccessLog.NAME);

    private final DecoySite site;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        if (!Boolean.TRUE.equals(ctx.channel().attr(DecoyAllowHandler.DECOY).get())) {
            ctx.fireChannelRead(request.retain());
            return;
        }
        DecoyAnswer answer = site.answer(request.method(), request.uri());
        HttpResponseStatus status = answer.status() == null ? HttpResponseStatus.OK : answer.status();
        ACCESS_LOG.info("remote={}, method={}, uri={}, status={}",
                ctx.channel().remoteAddress(), request.method(), request.uri(), status.code());
        byte[] representation = answer.body() == null ? new byte[0] : answer.body();
        boolean head = HttpMethod.HEAD.equals(request.method());
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1,
                status,
                head ? Unpooled.EMPTY_BUFFER : Unpooled.wrappedBuffer(representation));
        if (answer.contentType() != null) {
            response.headers().set(HttpHeaderNames.CONTENT_TYPE, answer.contentType());
        }
        response.headers().set(HttpHeaderNames.CONTENT_LENGTH, representation.length);
        if (status == HttpResponseStatus.METHOD_NOT_ALLOWED || HttpMethod.OPTIONS.equals(request.method())) {
            response.headers().set(HttpHeaderNames.ALLOW, "GET, HEAD, OPTIONS");
        }
        if (HttpUtil.isKeepAlive(request)) {
            response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.KEEP_ALIVE);
            ctx.writeAndFlush(response);
        } else {
            response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
            ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }
    }
}
