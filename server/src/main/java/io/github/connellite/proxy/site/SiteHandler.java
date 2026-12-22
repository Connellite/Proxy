package io.github.connellite.proxy.site;

import com.google.common.net.InetAddresses;
import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.proxy.IdleCloseHandler;
import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.RelayHandler;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.github.connellite.proxy.proxy.outbound.OutboundRoute;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.CharsetUtil;
import io.netty.util.ReferenceCountUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * One client connection of a published site. Its requests go to the upstream over one HTTP/1.1
 * connection, so responses come back in request order. A 101 response turns both sides into byte copies.
 */
@Slf4j
final class SiteHandler extends ChannelInboundHandlerAdapter {

    private static final int MAX_INITIAL_LINE = 8192;
    /** Sign-in pages such as Keycloak send large cookies. */
    private static final int MAX_HEADER_SIZE = 65536;
    private static final int MAX_CHUNK_SIZE = 8192;

    private final ProxyProperties properties;
    private final Executor resolver;
    /** Messages read before the upstream is connected, or client bytes read while the codecs are removed. */
    private final List<Object> pending = new ArrayList<>();
    private Channel client;
    private Site site;
    private String remoteAddr;
    private int publicPort;
    private String publicAuthority;
    private Channel upstream;
    private boolean connecting;
    private boolean upgrading;

    SiteHandler(ProxyProperties properties, Executor resolver) {
        this.properties = properties;
        this.resolver = resolver;
    }

    static HttpServerCodec serverCodec() {
        return new HttpServerCodec(MAX_INITIAL_LINE, MAX_HEADER_SIZE, MAX_CHUNK_SIZE);
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        client = ctx.channel();
        publicPort = ((InetSocketAddress) client.localAddress()).getPort();
        if (client.remoteAddress() instanceof InetSocketAddress inet && inet.getAddress() != null) {
            remoteAddr = inet.getAddress().getHostAddress();
        }
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof ByteBuf) {
            // Only while the HTTP codecs are being removed after a 101.
            pending.add(msg);
            return;
        }
        if (msg instanceof HttpRequest request) {
            if (request.decoderResult().isFailure()) {
                ReferenceCountUtil.release(msg);
                respond(ctx, HttpResponseStatus.BAD_REQUEST, "Bad request");
                return;
            }
            if (site == null) {
                site = client.attr(SiteSniHandler.SITE).get();
            }
            if (site == null) {
                ReferenceCountUtil.release(msg);
                ctx.close();
                return;
            }
            // Use the accepted TLS endpoint, never a client-supplied Host or Forwarded value.
            publicAuthority = site.name() + (publicPort == 443 ? "" : ":" + publicPort);
            rewrite(request.headers());
        }
        if (upstream != null) {
            upstream.write(msg).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
            if (!upstream.isWritable()) {
                client.config().setAutoRead(false);
            }
            return;
        }
        pending.add(msg);
        if (!connecting && site != null) {
            connecting = true;
            connect(ctx);
        }
    }

    @Override
    public void channelReadComplete(ChannelHandlerContext ctx) {
        if (upstream != null) {
            upstream.flush();
        }
        ctx.fireChannelReadComplete();
    }

    @Override
    public void channelWritabilityChanged(ChannelHandlerContext ctx) {
        if (client.isWritable() && upstream != null) {
            upstream.config().setAutoRead(true);
        }
        ctx.fireChannelWritabilityChanged();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        releasePending();
        RelayHandler.closeOnFlush(upstream);
        ctx.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.debug("Site connection from {} closed: {}", remoteAddr, cause.toString());
        ctx.close();
    }

    /**
     * Runs on the shared event loop once the 101 response is written to the client. The client codec goes
     * first: bytes the upstream sent right after the 101 are then written to the client as they are.
     */
    void upgrade(Channel upstreamChannel) {
        upgrading = true;
        client.pipeline().remove(HttpServerCodec.class);
        upstreamChannel.pipeline().remove(HttpClientCodec.class);
        upgrading = false;
        for (Object msg : pending) {
            upstream.write(msg).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
        }
        pending.clear();
        upstream.flush();
        client.pipeline().replace(this, "relay", new RelayHandler(upstream, null));
        upstreamChannel.pipeline().replace(UpstreamHandler.class, "relay", new RelayHandler(client, null));
        client.config().setAutoRead(true);
        upstreamChannel.config().setAutoRead(true);
    }

    boolean isUpgrading() {
        return upgrading;
    }

    private void rewrite(HttpHeaders headers) {
        for (String name : headers.names()) {
            if (name.equalsIgnoreCase("Forwarded") || StringUtils.startsWithIgnoreCase(name, "X-Forwarded-")) {
                headers.remove(name);
            }
        }
        headers.set(HttpHeaderNames.HOST, site.hostHeader());
        boolean defaultHost = false;
        boolean explicitPort = false;
        for (SiteHeaders.Rule rule : site.headers()) {
            String value = SiteHeaders.expand(rule.value(), remoteAddr, site.name());
            if ("X-Forwarded-Host".equalsIgnoreCase(rule.name()) && SiteHeaders.HOST.equals(rule.value())) {
                // Also applies to the default rule already saved by older versions.
                value = publicAuthority;
                defaultHost = true;
            }
            if ("X-Forwarded-Port".equalsIgnoreCase(rule.name())) {
                explicitPort = true;
            }
            if (StringUtils.isEmpty(value)) {
                headers.remove(rule.name());
            } else {
                headers.set(rule.name(), value);
            }
        }
        if (defaultHost && !explicitPort) {
            headers.setInt("X-Forwarded-Port", publicPort);
        }
    }

    void rewriteLocation(HttpHeaders headers) {
        if (!site.proxyRedirect()) {
            return;
        }
        String location = headers.get(HttpHeaderNames.LOCATION);
        if (location == null) {
            return;
        }
        try {
            URI uri = new URI(location);
            String scheme = uri.getScheme();
            if (scheme != null && !"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return;
            }
            int port = uri.getPort() < 0 ? ("https".equalsIgnoreCase(scheme) ? 443 : 80) : uri.getPort();
            if (uri.getRawUserInfo() != null || port != site.upstreamPort()
                    || !site.upstreamHost().equalsIgnoreCase(StringUtils.strip(uri.getHost(), "[]"))) {
                return;
            }
            // Keep the original escaped path, query and fragment byte for byte.
            int end = location.indexOf("//") + 2 + uri.getRawAuthority().length();
            headers.set(HttpHeaderNames.LOCATION, "https://" + publicAuthority + location.substring(end));
        } catch (URISyntaxException ignored) {
            // Pass malformed upstream values through unchanged.
        }
    }

    private void connect(ChannelHandlerContext ctx) {
        client.config().setAutoRead(false);
        String host = site.upstreamHost();
        int port = site.upstreamPort();
        if (InetAddresses.isInetAddress(host)) {
            open(ctx, new InetSocketAddress(InetAddresses.forString(host), port));
            return;
        }
        CompletableFuture.supplyAsync(() -> {
                    try {
                        return OutboundRoute.resolveNow(host, port).getAddress();
                    } catch (IOException ex) {
                        throw new CompletionException(ex);
                    }
                }, resolver)
                .whenComplete((address, error) -> client.eventLoop().execute(() -> {
                    if (error != null) {
                        fail(ctx, error instanceof CompletionException && error.getCause() != null ? error.getCause() : error);
                        return;
                    }
                    open(ctx, new InetSocketAddress(address, port));
                }));
    }

    private void open(ChannelHandlerContext ctx, InetSocketAddress target) {
        if (!client.isActive()) {
            releasePending();
            return;
        }
        Bootstrap bootstrap = OutboundRoute.tcp(client.eventLoop())
                .option(ChannelOption.TCP_NODELAY, true)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, Math.max(1, properties.getConnectTimeoutMs()))
                .handler(new ChannelInitializer<>() {
                    @Override
                    protected void initChannel(Channel ch) {
                        ch.pipeline().addLast(new IdleStateHandler(
                                0, 0, properties.getIdleTimeoutSeconds(), TimeUnit.SECONDS));
                        ch.pipeline().addLast(new IdleCloseHandler());
                        ch.pipeline().addLast(new HttpClientCodec(MAX_INITIAL_LINE, MAX_HEADER_SIZE, MAX_CHUNK_SIZE));
                        ch.pipeline().addLast(new UpstreamHandler(client, SiteHandler.this));
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                    }
                });
        bootstrap.connect(target).addListener((ChannelFutureListener) future -> {
            if (!future.isSuccess()) {
                fail(ctx, future.cause());
                return;
            }
            if (!client.isActive()) {
                releasePending();
                future.channel().close();
                return;
            }
            upstream = future.channel();
            for (Object msg : pending) {
                upstream.write(msg).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
            }
            pending.clear();
            upstream.flush();
            client.config().setAutoRead(true);
        });
    }

    private void fail(ChannelHandlerContext ctx, Throwable cause) {
        log.warn("Site {} cannot reach {}:{}: {}", site.name(), site.upstreamHost(), site.upstreamPort(), cause.toString());
        releasePending();
        respond(ctx, HttpResponseStatus.BAD_GATEWAY, "Unable to reach the site");
    }

    private void respond(ChannelHandlerContext ctx, HttpResponseStatus status, String message) {
        if (!client.isActive()) {
            return;
        }
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, status, Unpooled.copiedBuffer(message, CharsetUtil.UTF_8));
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8");
        response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
        HttpUtil.setContentLength(response, response.content().readableBytes());
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    private void releasePending() {
        for (Object msg : pending) {
            ReferenceCountUtil.release(msg);
        }
        pending.clear();
    }
}
