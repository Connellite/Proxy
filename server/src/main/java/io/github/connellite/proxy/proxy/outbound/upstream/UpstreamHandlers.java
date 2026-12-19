package io.github.connellite.proxy.proxy.outbound.upstream;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.UpstreamSnapshot;
import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.outbound.routing.OutboundIpTtl;
import io.github.connellite.proxy.proxy.outbound.tweaks.OutboundTweaks;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.socksx.v5.Socks5ClientEncoder;
import io.netty.handler.codec.socksx.v5.Socks5InitialResponseDecoder;
import io.netty.handler.ssl.SslContext;

/** Builds a fresh proxy handshake pipeline for each connection. */
public final class UpstreamHandlers {

    private UpstreamHandlers() {
    }

    public static ChannelInitializer<SocketChannel> http(UpstreamSnapshot upstream, String authority,
                                                         TunnelCallback callback, AppSettings settings,
                                                         SslContext sslContext) {
        int ttl = settings.getOutboundTtl();
        OutboundTweaks tweaks = OutboundTweaks.from(settings);
        return sslContext == null
                ? new HttpConnectUpstreamHandler(upstream, authority, callback, ttl, tweaks)
                : new HttpsConnectUpstreamHandler(sslContext, upstream, authority, callback, ttl, tweaks);
    }

    public static ChannelInitializer<SocketChannel> socks5(UpstreamSnapshot upstream, String targetHost,
                                                           int targetPort, TunnelCallback callback,
                                                           AppSettings settings) {
        boolean wantAuth = upstream.hasAuth();
        OutboundTweaks tweaks = OutboundTweaks.from(settings);
        return new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) {
                OutboundIpTtl.apply(ch, settings.getOutboundTtl());
                tweaks.install(ch.pipeline(), false);
                ch.pipeline().addLast(Socks5ClientEncoder.DEFAULT);
                ch.pipeline().addLast(new Socks5InitialResponseDecoder());
                ch.pipeline().addLast(new Socks5UpstreamHandler(upstream, targetHost, targetPort, wantAuth, callback));
                QuietCloseHandlerAdapter.installLast(ch.pipeline());
            }
        };
    }
}
