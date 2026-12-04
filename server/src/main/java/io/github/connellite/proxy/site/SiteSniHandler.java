package io.github.connellite.proxy.site;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.ssl.SniHandler;
import io.netty.handler.ssl.SslContext;
import io.netty.util.AttributeKey;
import io.netty.util.Mapping;
import io.netty.util.concurrent.Future;

import java.net.InetSocketAddress;

/**
 * Picks the site by SNI and hands the handshake to its certificate. An unknown name, a site without a
 * usable pair, or a client outside the site's networks fails the lookup, and the connection closes
 * before the server sends any certificate.
 */
final class SiteSniHandler extends SniHandler {

    static final AttributeKey<Site> SITE = AttributeKey.valueOf("publishedSite");

    private final SiteCatalog catalog;

    SiteSniHandler(SiteCatalog catalog) {
        super((Mapping<String, SslContext>) hostname -> null);
        this.catalog = catalog;
    }

    @Override
    protected Future<SslContext> lookup(ChannelHandlerContext ctx, String hostname) {
        if (hostname == null || hostname.isEmpty()) {
            return ctx.executor().newFailedFuture(new IllegalStateException("no sni"));
        }
        Site site = catalog.site(hostname);
        if (site == null) {
            return ctx.executor().newFailedFuture(new IllegalStateException("no site " + hostname));
        }
        if (site.context() == null) {
            return ctx.executor().newFailedFuture(new IllegalStateException("no certificate for " + hostname));
        }
        InetSocketAddress remote = ctx.channel().remoteAddress() instanceof InetSocketAddress inet ? inet : null;
        if (!site.allow().allows(remote == null ? null : remote.getAddress())) {
            return ctx.executor().newFailedFuture(new IllegalStateException("address not allowed for " + hostname));
        }
        ctx.channel().attr(SITE).set(site);
        return ctx.executor().newSucceededFuture(site.context());
    }
}
