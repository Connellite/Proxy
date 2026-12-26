package io.github.connellite.proxy.webproxy;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.proxy.UserTrafficShaping;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.handler.codec.http.cookie.Cookie;
import io.netty.handler.codec.http.cookie.ServerCookieDecoder;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.ImmediateEventExecutor;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipInputStream;

import static io.netty.handler.codec.http.HttpResponseStatus.*;

@ChannelHandler.Sharable
final class WebProxyHttp extends SimpleChannelInboundHandler<FullHttpRequest> {
    static final AttributeKey<AuthenticatedSession> USER = AttributeKey.valueOf(WebProxyHttp.class, "user");
    private final String cookieName;
    private final String cookieFlags;
    private static final String HTML = "text/html; charset=utf-8";
    private final byte[] loginPage;

    private record Login(AuthenticatedSession user, ChannelGroup sockets) {
    }

    private final Cache<String, Login> sessions = Caffeine.newBuilder().maximumSize(4096)
            .expireAfterWrite(8, TimeUnit.HOURS).executor(Runnable::run)
            .removalListener((String token, Login login, RemovalCause cause) -> {
                if (login != null) login.sockets.close();
            }).build();
    private final Cache<String, AtomicInteger> attempts = Caffeine.newBuilder()
            .maximumSize(8192).expireAfterWrite(1, TimeUnit.MINUTES).build();
    private final Map<String, byte[]> files = new HashMap<>();
    private final ProxyAuthService auth;
    private final ProxyMetrics metrics;
    private final String scheme;
    private final String hostname;
    private final String portSuffix;
    final String script;

    WebProxyHttp(AppSettings settings, WebProxyTls tls, ProxyAuthService auth, ProxyMetrics metrics) throws IOException {
        this.auth = auth;
        this.metrics = metrics;
        boolean secure = tls.outer() != null;
        scheme = secure ? "https://" : "http://";
        hostname = settings.getWebProxyServerName();
        int port = settings.getWebProxyPort();
        portSuffix = port == (secure ? 443 : 80) ? "" : ":" + port;
        cookieName = secure ? "__Host-ProxySession" : "ProxyTestSession-" + port;
        cookieFlags = "; Path=/; HttpOnly; SameSite=Strict" + (secure ? "; Secure" : "");
        try (var input = new ClassPathResource("static/webproxy/login.html").getInputStream()) {
            loginPage = input.readAllBytes();
        }
        try (var input = new ClassPathResource("webproxy/wisp/server.js").getInputStream()) {
            script = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (var zip = new ZipInputStream(new ClassPathResource("webproxy/www.zip").getInputStream())) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory()) files.put("/" + entry.getName(), zip.readAllBytes());
            }
        }
        if (!files.containsKey("/index.html")) throw new IOException("Missing Phosphur");
        for (String file : List.of("scramjet.js", "scramjet.wasm")) {
            try (var input = new ClassPathResource("webproxy/scramjet/package/dist/" + file).getInputStream()) {
                files.put("/vendor/scramjet/" + file, input.readAllBytes());
            }
        }
        files.put("/config", tls.config());
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest req) {
        String host = hostname;
        if (host == null || host.isBlank()) {
            InetSocketAddress local = (InetSocketAddress) ctx.channel().localAddress();
            host = local.getAddress().getHostAddress();
            if (local.getAddress().isLoopbackAddress()
                    && ("localhost" + portSuffix).equalsIgnoreCase(req.headers().get("Host"))) {
                host = "localhost";
            }
        }
        String authority = host + portSuffix;
        if (!req.decoderResult().isSuccess() || !authority.equalsIgnoreCase(req.headers().get("Host"))
                || ctx.channel().attr(USER).get() != null) {
            ctx.close();
            return;
        }
        String path = new QueryStringDecoder(req.uri()).path();
        boolean wisp = "/wisp/".equals(req.uri());
        boolean post = HttpMethod.POST.equals(req.method());
        if ((wisp || post) && !(scheme + authority).equalsIgnoreCase(req.headers().get("Origin"))) {
            error(ctx, FORBIDDEN);
            return;
        }
        String token = ServerCookieDecoder.STRICT.decode(req.headers().get("Cookie", "")).stream()
                .filter(cookie -> cookieName.equals(cookie.name())).map(Cookie::value).findFirst().orElse("");
        if (post && "/logout".equals(path)) {
            sessions.invalidate(token);
            redirect(ctx, "; Max-Age=0");
            return;
        }
        if (post && "/login".equals(path)) {
            login(ctx, req, token);
            return;
        }
        if (!HttpMethod.GET.equals(req.method())) {
            error(ctx, METHOD_NOT_ALLOWED);
            return;
        }
        Login login = sessions.getIfPresent(token);
        if (login == null) {
            if ("/".equals(path)) respond(ctx, OK, HTML, loginPage, null);
            else error(ctx, UNAUTHORIZED);
            return;
        }
        if (wisp) {
            if (!"websocket".equalsIgnoreCase(req.headers().get("Upgrade"))) {
                error(ctx, BAD_REQUEST);
                return;
            }
            if (!metrics.track(ctx.channel(), login.user)) {
                error(ctx, TOO_MANY_REQUESTS);
                return;
            }
            login.sockets.add(ctx.channel());
            if (!ctx.channel().isActive()) return;
            ctx.channel().attr(USER).set(login.user);
            UserTrafficShaping.install(ctx.channel(), login.user);
            ctx.fireChannelRead(req.retain());
            return;
        }
        if ("/".equals(path)) path = "/index.html";
        byte[] body = files.get(path);
        if (body == null) {
            error(ctx, NOT_FOUND);
            return;
        }
        String type = switch (path.substring(path.lastIndexOf('.') + 1)) {
            case "js" -> "text/javascript";
            case "wasm" -> "application/wasm";
            case "css" -> "text/css";
            case "html" -> HTML;
            case "woff2" -> "font/woff2";
            case "webmanifest" -> "application/manifest+json";
            case "svg" -> "image/svg+xml";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "ico" -> "image/x-icon";
            default -> "text/plain";
        };
        respond(ctx, OK, type, body, null);
    }

    private void login(ChannelHandlerContext ctx, FullHttpRequest req, String oldToken) {
        String ip = ((InetSocketAddress) ctx.channel().remoteAddress()).getAddress().getHostAddress();
        if (attempts.get(ip, ignored -> new AtomicInteger()).incrementAndGet() > 10) {
            error(ctx, TOO_MANY_REQUESTS);
            return;
        }
        var values = new QueryStringDecoder(req.content().toString(StandardCharsets.UTF_8), false).parameters();
        var user = auth.authenticateWebProxy(values.getOrDefault("username", List.of("")).get(0),
                values.getOrDefault("password", List.of("")).get(0));
        if (user.isEmpty()) {
            error(ctx, UNAUTHORIZED);
            return;
        }
        attempts.invalidate(ip);
        sessions.invalidate(oldToken);
        String token = UUID.randomUUID().toString();
        sessions.put(token, new Login(user.get(), new DefaultChannelGroup(ImmediateEventExecutor.INSTANCE, true)));
        ctx.executor().schedule(() -> sessions.invalidate(token), 8, TimeUnit.HOURS);
        redirect(ctx, token);
    }

    private void redirect(ChannelHandlerContext ctx, String token) {
        respond(ctx, SEE_OTHER, HTML, new byte[0], cookieName + "=" + token + cookieFlags);
    }

    private void error(ChannelHandlerContext ctx, HttpResponseStatus status) {
        respond(ctx, status, "text/plain", status.reasonPhrase().getBytes(StandardCharsets.UTF_8), null);
    }

    private void respond(ChannelHandlerContext ctx, HttpResponseStatus status, String type, byte[] bytes, String cookie) {
        var response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status, Unpooled.wrappedBuffer(bytes));
        response.headers().set("Content-Type", type).set("Content-Length", bytes.length)
                .set("Cache-Control", "private, no-store").set("X-Content-Type-Options", "nosniff")
                .set("Content-Security-Policy", "frame-ancestors 'self'; form-action 'self'")
                .set("Referrer-Policy", "same-origin").set("Connection", "close");
        if (cookie != null) response.headers().set("Set-Cookie", cookie).set("Location", "/");
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }
}
