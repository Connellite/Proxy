package io.github.connellite.proxy.tls;

import io.github.connellite.proxy.ServerListener;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Serves HTTP-01 tokens on port 80 while ACME orders are queued: the server certificate and
 * the certificates of published sites. It is not started with the other listeners.
 */
@Slf4j
@Component
public class AcmeHttp01Server implements ServerListener {

    public static final int PORT = 80;
    private static final String CHALLENGE_PREFIX = "/.well-known/acme-challenge/";

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;
    /** Token to key authorization. Cleared when the listener stops. */
    private final Map<String, String> authorizations = new ConcurrentHashMap<>();

    public void prepare(String token, String authorization) {
        authorizations.put(token, authorization);
    }

    /**
     * Binds port {@value #PORT} unless it is already bound. {@code start} stays on this class
     * because {@link ServerListener} has none.
     */
    public synchronized void start(String bindHost) throws InterruptedException {
        if (isRunning()) {
            return;
        }
        stopListener();
        bossGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        workerGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        serverChannel = new ServerBootstrap().group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(new HttpServerCodec());
                        ch.pipeline().addLast(new HttpObjectAggregator(1024));
                        ch.pipeline().addLast(new Handler(authorizations::get));
                    }
                })
                .bind(new InetSocketAddress(bindHost, PORT)).sync().channel();
        log.info("ACME HTTP-01 listening on {}:{}", bindHost, PORT);
    }

    @Override
    public synchronized boolean isRunning() {
        return serverChannel != null && serverChannel.isActive();
    }

    @Override
    public synchronized void stop() {
        stopListener();
        authorizations.clear();
    }

    private void stopListener() {
        if (serverChannel != null) {
            serverChannel.close();
            serverChannel = null;
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS);
            bossGroup = null;
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS);
            workerGroup = null;
        }
    }

    static final class Handler extends SimpleChannelInboundHandler<FullHttpRequest> {

        private final Function<String, String> authorization;

        Handler(Function<String, String> authorization) {
            this.authorization = authorization;
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
            String path = new QueryStringDecoder(request.uri()).path();
            String body = request.method() == HttpMethod.GET && path.startsWith(CHALLENGE_PREFIX)
                    ? authorization.apply(path.substring(CHALLENGE_PREFIX.length()))
                    : null;
            if (body != null) {
                respond(ctx, HttpResponseStatus.OK, body);
                return;
            }
            respond(ctx, HttpResponseStatus.NOT_FOUND, "");
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }

        private static void respond(ChannelHandlerContext ctx, HttpResponseStatus status, String body) {
            byte[] bytes = body.getBytes(StandardCharsets.US_ASCII);
            FullHttpResponse response = new DefaultFullHttpResponse(
                    HttpVersion.HTTP_1_1, status, Unpooled.wrappedBuffer(bytes));
            response.headers().set(HttpHeaderNames.CONTENT_TYPE, HttpHeaderValues.TEXT_PLAIN);
            response.headers().set(HttpHeaderNames.CONTENT_LENGTH, bytes.length);
            ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }
    }
}
