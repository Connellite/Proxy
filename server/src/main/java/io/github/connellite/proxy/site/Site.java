package io.github.connellite.proxy.site;

import io.github.connellite.proxy.util.AllowNetworks;
import io.netty.handler.ssl.SslContext;

import java.util.List;

/**
 * One enabled published site as new connections see it.
 *
 * @param name    public name, lower case, the SNI clients send
 * @param context {@code null} when the site has no usable certificate pair
 */
public record Site(long routeId,
                   String name,
                   String upstreamHost,
                   int upstreamPort,
                   boolean proxyRedirect,
                   AllowNetworks allow,
                   List<SiteHeaders.Rule> headers,
                   SslContext context) {

    /** The upstream's own name, as a browser would send it for {@code http://upstreamHost:upstreamPort}. */
    public String hostHeader() {
        String host = upstreamHost.indexOf(':') >= 0 ? "[" + upstreamHost + "]" : upstreamHost;
        return upstreamPort == 80 ? host : host + ":" + upstreamPort;
    }
}
