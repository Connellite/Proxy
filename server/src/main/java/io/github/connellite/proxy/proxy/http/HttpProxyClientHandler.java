package io.github.connellite.proxy.proxy.http;

import com.google.common.base.Throwables;
import com.google.common.net.HostAndPort;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.proxy.outbound.tweaks.HttpHeaderMangleEncoder;
import io.github.connellite.proxy.proxy.outbound.upstream.TunnelCallback;
import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.RelayHandler;
import io.github.connellite.proxy.proxy.UserTrafficShaping;
import io.github.connellite.proxy.service.HttpRequestHeaderService;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.UserConnectionLog;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpContent;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseDecoder;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.LastHttpContent;
import io.netty.util.AttributeKey;
import io.netty.util.CharsetUtil;
import io.netty.util.ReferenceCountUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.lang.reflect.InaccessibleObjectException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
public class HttpProxyClientHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    static final AttributeKey<AuthenticatedSession> SESSION_KEY = AttributeKey.valueOf("proxySession");

    protected final ProxyAuthService authService;
    private final ProxyMetrics metrics;
    private final OutboundConnector outboundConnector;
    private final HttpRequestHeaderService requestHeaderService;
    private final UserConnectionLog connectionLog;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        AuthenticatedSession session = ctx.channel().attr(SESSION_KEY).get();
        if (session == null) {
            Optional<AuthenticatedSession> authenticated = authenticate(request);
            if (authRequired()) {
                if (authenticated.isEmpty()) {
                    sendProxyAuthRequired(ctx);
                    return;
                }
                session = authenticated.get();
                if (!metrics.track(ctx.channel(), session)) {
                    refuseLimit(ctx, session);
                    return;
                }
                ctx.channel().attr(SESSION_KEY).set(session);
                UserTrafficShaping.install(ctx.channel(), session);
            } else {
                session = authenticated.orElse(null);
                if (!metrics.track(ctx.channel(), session)) {
                    refuseLimit(ctx, session);
                    return;
                }
                if (session != null) {
                    ctx.channel().attr(SESSION_KEY).set(session);
                    UserTrafficShaping.install(ctx.channel(), session);
                }
            }
        }

        if (HttpMethod.CONNECT.equals(request.method())) {
            handleConnect(ctx, request, session);
        } else {
            handleHttp(ctx, request, session);
        }
    }

    protected boolean authRequired() {
        return authService.isHttpAuthRequired();
    }

    String getProtocol() {
        return "HTTP";
    }

    private void refuseLimit(ChannelHandlerContext ctx, AuthenticatedSession session) {
        connectionLog.open(remote(ctx.channel()), session == null ? null : session.userId(), getProtocol()).finish("Limit");
        sendError(ctx, HttpResponseStatus.PROXY_AUTHENTICATION_REQUIRED, "Connection limit reached");
    }

    private Optional<AuthenticatedSession> authenticate(FullHttpRequest request) {
        String header = request.headers().get(HttpHeaderNames.PROXY_AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) {
            return Optional.empty();
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
            int idx = decoded.indexOf(':');
            if (idx < 0) {
                return Optional.empty();
            }
            return authService.authenticate(decoded.substring(0, idx), decoded.substring(idx + 1));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private void handleConnect(ChannelHandlerContext ctx, FullHttpRequest request, AuthenticatedSession session) {
        ConnectTarget target;
        try {
            target = parseConnectTarget(request.uri());
        } catch (IllegalArgumentException ex) {
            sendError(ctx, HttpResponseStatus.BAD_REQUEST, "Invalid CONNECT target");
            return;
        }
        String host = target.host();
        int port = target.port();

        Channel inbound = ctx.channel();
        String userId = session == null ? null : session.userId();
        UserConnectionLog.Tracker tracker = connectionLog.open(remote(inbound), userId, getProtocol());

        outboundConnector.openTunnel(inbound, host, port, new TunnelCallback() {
            @Override
            public void onSuccess(Channel outbound) {
                outbound.pipeline().addLast(new RelayHandler(inbound,
                        bytes -> {
                            metrics.recordTraffic(userId, 0, bytes);
                            tracker.addDown(bytes);
                        },
                        () -> metrics.allowMoreTraffic(session)));
                QuietCloseHandlerAdapter.installLast(outbound.pipeline());
                DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                        HttpVersion.HTTP_1_1,
                        new HttpResponseStatus(200, "Connection Established"),
                        Unpooled.EMPTY_BUFFER,
                        new DefaultHttpHeaders(),
                        new DefaultHttpHeaders());
                inbound.writeAndFlush(response).addListener((ChannelFutureListener) written -> {
                    if (!written.isSuccess()) {
                        outbound.close();
                        inbound.close();
                        return;
                    }
                    inbound.pipeline().remove(HttpObjectAggregator.class);
                    inbound.pipeline().remove(HttpProxyClientHandler.this);
                    if (inbound.pipeline().get(HttpServerCodec.class) != null) {
                        inbound.pipeline().remove(HttpServerCodec.class);
                    }
                    inbound.pipeline().addLast(new RelayHandler(outbound,
                            bytes -> {
                                metrics.recordTraffic(userId, bytes, 0);
                                tracker.addUp(bytes);
                            },
                            () -> metrics.allowMoreTraffic(session)));
                    QuietCloseHandlerAdapter.installLast(inbound.pipeline());
                    inbound.config().setAutoRead(true);
                    outbound.config().setAutoRead(true);
                });
                inbound.closeFuture().addListener(future -> tracker.finish("Connected"));
            }

            @Override
            public void onFailure(Throwable cause) {
                tracker.finish("Failed");
                logFailure("CONNECT", host, port, cause);
                sendError(ctx, HttpResponseStatus.BAD_GATEWAY, "Unable to connect to target");
            }
        });
    }

    static ConnectTarget parseConnectTarget(String authority) {
        HostAndPort target = HostAndPort.fromString(authority)
                .requireBracketsForIPv6()
                .withDefaultPort(443);
        if (StringUtils.isBlank(target.getHost())) {
            throw new IllegalArgumentException("CONNECT target host is required");
        }
        return new ConnectTarget(target.getHost(), target.getPort());
    }

    private void handleHttp(ChannelHandlerContext ctx, FullHttpRequest request, AuthenticatedSession session) {
        URI uri;
        try {
            uri = URI.create(request.uri());
        } catch (Exception ex) {
            sendError(ctx, HttpResponseStatus.BAD_REQUEST, "Invalid request URI");
            return;
        }
        if (uri.getHost() == null) {
            sendError(ctx, HttpResponseStatus.BAD_REQUEST, "Absolute URI required for proxy requests");
            return;
        }
        String host = uri.getHost();
        int port = uri.getPort() > 0 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null) {
            path = path + "?" + uri.getRawQuery();
        }

        FullHttpRequest outboundRequest = request.retainedDuplicate();
        outboundRequest.setUri(path);
        outboundRequest.headers().set(HttpHeaderNames.HOST, uri.getPort() > 0 ? host + ":" + port : host);

        outboundRequest.headers().remove(HttpHeaderNames.PROXY_AUTHORIZATION);
        outboundRequest.headers().remove("Proxy-Connection");
        for (HttpRequestHeaderService.AppliedHeader header : requestHeaderService.current()) {
            if (StringUtils.isBlank(header.value())) {
                outboundRequest.headers().remove(header.name());
            } else {
                outboundRequest.headers().set(header.name(), header.value());
            }
        }

        Channel inbound = ctx.channel();
        String userId = session == null ? null : session.userId();
        UserConnectionLog.Tracker tracker = connectionLog.open(remote(inbound), userId, getProtocol());

        outboundConnector.openTunnel(inbound, host, port, new TunnelCallback() {
            @Override
            public void onSuccess(Channel outbound) {
                outbound.pipeline().addLast(HttpHeaderMangleEncoder.forChannel(outbound));
                outbound.pipeline().addLast(new HttpResponseDecoder());
                outbound.pipeline().addLast(new ChannelInboundHandlerAdapter() {
                    @Override
                    public void channelRead(ChannelHandlerContext c, Object msg) {
                        if (msg instanceof ByteBuf buf) {
                            int readable = buf.readableBytes();
                            metrics.recordTraffic(userId, 0, readable);
                            tracker.addDown(readable);
                        } else if (msg instanceof HttpContent content) {
                            int readable = content.content().readableBytes();
                            metrics.recordTraffic(userId, 0, readable);
                            tracker.addDown(readable);
                        }
                        if (!metrics.allowMoreTraffic(session)) {
                            ReferenceCountUtil.release(msg);
                            c.close();
                            RelayHandler.closeOnFlush(inbound);
                            return;
                        }
                        if (inbound.isActive()) {
                            inbound.writeAndFlush(msg).addListener((ChannelFutureListener) f -> {
                                if (!f.isSuccess()) {
                                    c.close();
                                }
                            });
                        } else {
                            ReferenceCountUtil.release(msg);
                        }
                        if (msg instanceof LastHttpContent) {
                            c.close();
                        }
                    }

                    @Override
                    public void channelInactive(ChannelHandlerContext c) {
                        tracker.finish("Connected");
                        RelayHandler.closeOnFlush(inbound);
                    }

                    @Override
                    public void exceptionCaught(ChannelHandlerContext c, Throwable cause) {
                        RelayHandler.closeOnFlush(c.channel());
                    }
                });
                QuietCloseHandlerAdapter.installLast(outbound.pipeline());
                int requestBytes = outboundRequest.content().readableBytes();
                metrics.recordTraffic(userId, requestBytes, 0);
                tracker.addUp(requestBytes);
                if (!metrics.allowMoreTraffic(session)) {
                    outboundRequest.release();
                    outbound.close();
                    RelayHandler.closeOnFlush(inbound);
                    return;
                }
                outbound.writeAndFlush(outboundRequest).addListener((ChannelFutureListener) written -> {
                    if (!written.isSuccess()) {
                        outbound.close();
                        inbound.close();
                    }
                });
                inbound.closeFuture().addListener(f -> outbound.close());
            }

            @Override
            public void onFailure(Throwable cause) {
                tracker.finish("Failed");
                outboundRequest.release();
                logFailure("HTTP forward", host, port, cause);
                sendError(ctx, HttpResponseStatus.BAD_GATEWAY, "Unable to connect to target");
            }
        });
    }

    static void logFailure(String operation, String host, int port, Throwable cause) {
        Throwable root = Throwables.getRootCause(cause);
        if (root instanceof InaccessibleObjectException) {
            log.error("{} failed to {}:{} — {}", operation, host, port, root.toString());
        } else {
            log.debug("{} failed to {}:{} — {}", operation, host, port, cause.toString());
        }
    }

    private void sendProxyAuthRequired(ChannelHandlerContext ctx) {
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1,
                HttpResponseStatus.PROXY_AUTHENTICATION_REQUIRED,
                Unpooled.copiedBuffer("Proxy authentication required", CharsetUtil.UTF_8));
        response.headers().set(HttpHeaderNames.PROXY_AUTHENTICATE, "Basic realm=\"Proxy\"");
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8");
        HttpUtil.setContentLength(response, response.content().readableBytes());
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    private void sendError(ChannelHandlerContext ctx, HttpResponseStatus status, String message) {
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1,
                status,
                Unpooled.copiedBuffer(message, CharsetUtil.UTF_8));
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/plain; charset=UTF-8");
        response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
        HttpUtil.setContentLength(response, response.content().readableBytes());
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.debug("HTTP proxy client error: {}", cause.toString());
        ctx.close();
    }

    record ConnectTarget(String host, int port) {
    }

    private static InetSocketAddress remote(Channel channel) {
        if (channel.remoteAddress() instanceof InetSocketAddress address) {
            return address;
        }
        return null;
    }
}
