package io.github.connellite.proxy.site;

import io.github.connellite.proxy.proxy.RelayHandler;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.HttpResponse;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.LastHttpContent;
import io.netty.util.ReferenceCountUtil;
import lombok.extern.slf4j.Slf4j;

/** Upstream side of a site connection: writes each response part back to the client. */
@Slf4j
final class UpstreamHandler extends ChannelInboundHandlerAdapter {

    private final Channel client;
    private final SiteHandler siteHandler;
    private boolean switching;

    UpstreamHandler(Channel client, SiteHandler siteHandler) {
        this.client = client;
        this.siteHandler = siteHandler;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!client.isActive()) {
            ReferenceCountUtil.release(msg);
            ctx.close();
            return;
        }
        if (msg instanceof HttpResponse response) {
            if (response.status().code() >= 300 && response.status().code() < 400) {
                siteHandler.rewriteLocation(response.headers());
            }
            switching = HttpResponseStatus.SWITCHING_PROTOCOLS.equals(response.status());
        }
        client.write(msg).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
        if (switching && msg instanceof LastHttpContent && !siteHandler.isUpgrading()) {
            switching = false;
            client.flush();
            siteHandler.upgrade(ctx.channel());
            return;
        }
        if (!client.isWritable()) {
            ctx.channel().config().setAutoRead(false);
        }
    }

    @Override
    public void channelReadComplete(ChannelHandlerContext ctx) {
        client.flush();
        ctx.fireChannelReadComplete();
    }

    @Override
    public void channelWritabilityChanged(ChannelHandlerContext ctx) {
        if (ctx.channel().isWritable()) {
            client.config().setAutoRead(true);
        }
        ctx.fireChannelWritabilityChanged();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        RelayHandler.closeOnFlush(client);
        ctx.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.debug("Site upstream {} closed: {}", ctx.channel().remoteAddress(), cause.toString());
        ctx.close();
    }
}
