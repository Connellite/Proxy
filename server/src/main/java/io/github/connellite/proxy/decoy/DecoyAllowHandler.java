package io.github.connellite.proxy.decoy;

import io.github.connellite.proxy.service.ProxyAllowCatalog;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.AttributeKey;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.function.Predicate;

/**
 * Opens the decoy site for an address outside the proxy allow list when that site is on.
 * An allowed address continues into the proxy. With the site off, the socket closes.
 */
public final class DecoyAllowHandler extends ChannelInboundHandlerAdapter {

    static final AttributeKey<Boolean> DECOY = AttributeKey.valueOf("decoySite");

    private final Predicate<InetAddress> allows;
    private final DecoySite site;

    public DecoyAllowHandler(ProxyAllowCatalog catalog, DecoySite site) {
        this(catalog::allows, site);
    }

    DecoyAllowHandler(Predicate<InetAddress> allows, DecoySite site) {
        this.allows = allows;
        this.site = site;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        InetAddress address = null;
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress remote) {
            address = remote.getAddress();
        }
        if (allows.test(address)) {
            ctx.fireChannelActive();
            return;
        }
        if (site.active()) {
            ctx.channel().attr(DECOY).set(Boolean.TRUE);
            ctx.fireChannelActive();
            return;
        }
        ctx.close();
    }
}
