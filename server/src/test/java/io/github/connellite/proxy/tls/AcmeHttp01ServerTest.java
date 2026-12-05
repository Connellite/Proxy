package io.github.connellite.proxy.tls;

import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AcmeHttp01ServerTest {

    @Test
    void returnsTheAuthorizationForThePreparedToken() {
        FullHttpResponse response = handle("/.well-known/acme-challenge/token-1", "token-1", "authorization-body");

        assertThat(response.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(response.headers().get(HttpHeaderNames.CONTENT_TYPE)).isEqualTo("text/plain");
        assertThat(response.content().toString(StandardCharsets.US_ASCII)).isEqualTo("authorization-body");
        response.release();
    }

    @Test
    void rejectsAnyOtherPath() {
        FullHttpResponse response = handle("/.well-known/acme-challenge/other", "token-1", "authorization-body");

        assertThat(response.status()).isEqualTo(HttpResponseStatus.NOT_FOUND);
        assertThat(response.content().readableBytes()).isZero();
        response.release();
    }

    @Test
    void answersEveryPreparedToken() {
        Map<String, String> tokens = Map.of("site-a", "body-a", "site-b", "body-b");
        EmbeddedChannel channel = new EmbeddedChannel(new AcmeHttp01Server.Handler(tokens::get));
        channel.writeInbound(new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET,
                "/.well-known/acme-challenge/site-b"));
        FullHttpResponse response = channel.readOutbound();

        assertThat(response.status()).isEqualTo(HttpResponseStatus.OK);
        assertThat(response.content().toString(StandardCharsets.US_ASCII)).isEqualTo("body-b");
        response.release();
    }

    private static FullHttpResponse handle(String path, String token, String authorization) {
        EmbeddedChannel channel = new EmbeddedChannel(
                new AcmeHttp01Server.Handler(Map.of(token, authorization)::get));
        channel.writeInbound(new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET, path));
        return channel.readOutbound();
    }
}
