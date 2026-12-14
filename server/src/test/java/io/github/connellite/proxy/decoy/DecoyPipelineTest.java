package io.github.connellite.proxy.decoy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

class DecoyPipelineTest {

    private static final byte[] HOME = "home-page".getBytes(StandardCharsets.UTF_8);
    private static final byte[] ABOUT = "about-page".getBytes(StandardCharsets.UTF_8);
    private static final byte[] MISSING = "missing-page".getBytes(StandardCharsets.UTF_8);
    private static final byte[] ICON = new byte[]{1, 2, 3};

    private final Logger access = (Logger) LoggerFactory.getLogger("decoy.access");
    private final ListAppender<ILoggingEvent> entries = new ListAppender<>();

    @BeforeEach
    void captureAccessLog() {
        entries.start();
        access.addAppender(entries);
    }

    @AfterEach
    void detachAccessLog() {
        access.detachAppender(entries);
        entries.stop();
    }

    @Test
    void deniedClientReceivesThePageForItsPath() {
        EmbeddedChannel marked = channel(address -> false, true);
        assertThat(marked.attr(DecoyAllowHandler.DECOY).get()).isTrue();
        marked.close();

        assertHtml(HttpMethod.GET, "/", HttpResponseStatus.OK, "home-page");
        assertMethodNotAllowed(HttpMethod.CONNECT, "example.com:443");
        assertMethodNotAllowed(HttpMethod.POST, "/");
        assertOptions("/", HttpResponseStatus.OK, "");
        assertOptions("/missing", HttpResponseStatus.NOT_FOUND, "missing-page");
        assertHead();
        assertHtml(HttpMethod.GET, "/about", HttpResponseStatus.OK, "about-page");
        assertHtml(HttpMethod.GET, "/missing", HttpResponseStatus.NOT_FOUND, "missing-page");

        EmbeddedChannel channel = channel(address -> false, true);
        channel.writeInbound(request(HttpMethod.GET, "/favicon.ico"));
        FullHttpResponse icon = channel.readOutbound();
        assertThat(icon.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(icon.headers().get(HttpHeaderNames.CONTENT_TYPE)).isEqualTo("image/png");
        assertThat(icon.headers().contains("Proxy-Authenticate")).isFalse();
        assertThat(icon.headers().contains(HttpHeaderNames.VIA)).isFalse();
        byte[] body = new byte[icon.content().readableBytes()];
        icon.content().readBytes(body);
        assertThat(body).containsExactly(ICON);
        icon.release();
        channel.finish();
        assertThat(entries.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
                "remote=embedded, method=GET, uri=/, status=200",
                "remote=embedded, method=CONNECT, uri=example.com:443, status=405",
                "remote=embedded, method=POST, uri=/, status=405",
                "remote=embedded, method=OPTIONS, uri=/, status=200",
                "remote=embedded, method=OPTIONS, uri=/missing, status=404",
                "remote=embedded, method=HEAD, uri=/, status=200",
                "remote=embedded, method=GET, uri=/about, status=200",
                "remote=embedded, method=GET, uri=/missing, status=404",
                "remote=embedded, method=GET, uri=/favicon.ico, status=200");
    }

    @Test
    void closesWhenTheSiteIsOffEvenIfPagesExist() {
        EmbeddedChannel channel = channel(address -> false, false);

        assertThat(channel.isOpen()).isFalse();
        assertThat(entries.list).isEmpty();
        assertThat(channel.attr(DecoyAllowHandler.DECOY).get()).isNull();
    }

    @Test
    void allowedClientIsNotAnsweredByTheDecoy() {
        Capture capture = new Capture();
        EmbeddedChannel channel = new EmbeddedChannel(
                new DecoyAllowHandler((Predicate<InetAddress>) address -> true, site(true)),
                new DecoyPageHandler(site(true)),
                capture);
        assertThat(channel.attr(DecoyAllowHandler.DECOY).get()).isNull();

        channel.writeInbound(request(HttpMethod.GET, "/"));

        assertThat((Object) channel.readOutbound()).isNull();
        assertThat(capture.request).isNotNull();
        assertThat(capture.request.uri()).isEqualTo("/");
        capture.request.release();
        channel.finish();
        assertThat(entries.list).isEmpty();
    }

    private static void assertHtml(HttpMethod method, String uri, HttpResponseStatus status, String body) {
        EmbeddedChannel channel = channel(address -> false, true);
        channel.writeInbound(request(method, uri));
        FullHttpResponse response = channel.readOutbound();
        assertThat(response.status()).isEqualTo(status);
        assertThat(response.headers().get(HttpHeaderNames.CONTENT_TYPE)).isEqualTo("text/html; charset=UTF-8");
        assertThat(response.headers().contains("Proxy-Authenticate")).isFalse();
        assertThat(response.headers().contains(HttpHeaderNames.VIA)).isFalse();
        assertThat(response.content().toString(StandardCharsets.UTF_8)).isEqualTo(body);
        assertThat(response.headers().get(HttpHeaderNames.CONNECTION)).isEqualTo("keep-alive");
        assertThat(channel.isOpen()).isTrue();
        response.release();
        channel.finish();
    }

    private static void assertHead() {
        EmbeddedChannel channel = channel(address -> false, true);
        channel.writeInbound(request(HttpMethod.HEAD, "/"));
        FullHttpResponse response = channel.readOutbound();
        assertThat(response.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(response.content().readableBytes()).isZero();
        assertThat(response.headers().getInt(HttpHeaderNames.CONTENT_LENGTH)).isEqualTo(HOME.length);
        assertThat(response.headers().get(HttpHeaderNames.CONNECTION)).isEqualTo("keep-alive");
        assertThat(channel.isOpen()).isTrue();
        response.release();
        channel.finish();
    }

    private static void assertOptions(String uri, HttpResponseStatus status, String body) {
        EmbeddedChannel channel = channel(address -> false, true);
        channel.writeInbound(request(HttpMethod.OPTIONS, uri));
        FullHttpResponse response = channel.readOutbound();
        assertThat(response.status()).isEqualTo(status);
        assertThat(response.content().toString(StandardCharsets.UTF_8)).isEqualTo(body);
        assertThat(response.headers().getInt(HttpHeaderNames.CONTENT_LENGTH)).isEqualTo(body.length());
        assertThat(response.headers().get(HttpHeaderNames.ALLOW)).isEqualTo("GET, HEAD, OPTIONS");
        if (status == HttpResponseStatus.OK) {
            assertThat(response.headers().contains(HttpHeaderNames.CONTENT_TYPE)).isFalse();
        }
        assertThat(response.headers().contains("Proxy-Authenticate")).isFalse();
        assertThat(channel.isOpen()).isTrue();
        response.release();
        channel.finish();
    }

    private static void assertMethodNotAllowed(HttpMethod method, String uri) {
        EmbeddedChannel channel = channel(address -> false, true);
        channel.writeInbound(request(method, uri));
        FullHttpResponse response = channel.readOutbound();
        assertThat(response.status()).isEqualTo(HttpResponseStatus.METHOD_NOT_ALLOWED);
        assertThat(response.content().readableBytes()).isZero();
        assertThat(response.headers().getInt(HttpHeaderNames.CONTENT_LENGTH)).isZero();
        assertThat(response.headers().get(HttpHeaderNames.ALLOW)).isEqualTo("GET, HEAD, OPTIONS");
        assertThat(response.headers().contains("Proxy-Authenticate")).isFalse();
        response.release();
        channel.finish();
    }

    private static EmbeddedChannel channel(Predicate<InetAddress> allows, boolean active) {
        return new EmbeddedChannel(
                new DecoyAllowHandler(allows, site(active)),
                new DecoyPageHandler(site(active)));
    }

    private static DefaultFullHttpRequest request(HttpMethod method, String uri) {
        return new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, method, uri);
    }

    private static DecoySite site(boolean active) {
        return new DecoySite() {
            @Override
            public boolean active() {
                return active;
            }

            @Override
            public DecoyAnswer answer(HttpMethod method, String uri) {
                if (HttpMethod.OPTIONS.equals(method)) {
                    if ("*".equals(uri) || "/".equals(uri) || "/about".equals(uri) || "/favicon.ico".equals(uri)) {
                        return new DecoyAnswer(HttpResponseStatus.OK, null, new byte[0]);
                    }
                    return new DecoyAnswer(HttpResponseStatus.NOT_FOUND, "text/html; charset=UTF-8", MISSING);
                }
                if (!HttpMethod.GET.equals(method) && !HttpMethod.HEAD.equals(method)) {
                    return new DecoyAnswer(HttpResponseStatus.METHOD_NOT_ALLOWED, "text/html; charset=UTF-8", new byte[0]);
                }
                if ("/".equals(uri)) {
                    return new DecoyAnswer(HttpResponseStatus.OK, "text/html; charset=UTF-8", HOME);
                }
                if ("/about".equals(uri)) {
                    return new DecoyAnswer(HttpResponseStatus.OK, "text/html; charset=UTF-8", ABOUT);
                }
                if ("/favicon.ico".equals(uri)) {
                    return new DecoyAnswer(HttpResponseStatus.OK, "image/png", ICON);
                }
                return new DecoyAnswer(HttpResponseStatus.NOT_FOUND, "text/html; charset=UTF-8", MISSING);
            }
        };
    }

    private static final class Capture extends SimpleChannelInboundHandler<FullHttpRequest> {
        private FullHttpRequest request;

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest message) {
            request = message.retain();
        }
    }
}
