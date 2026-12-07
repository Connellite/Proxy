package io.github.connellite.proxy.proxy.http;

import io.github.connellite.proxy.ServerListener;
import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.decoy.DecoyAllowHandler;
import io.github.connellite.proxy.decoy.DecoyPageHandler;
import io.github.connellite.proxy.decoy.DecoySite;
import io.github.connellite.proxy.proxy.IdleCloseHandler;
import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.service.HttpRequestHeaderService;
import io.github.connellite.proxy.service.ProxyAllowCatalog;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.UserConnectionLog;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.timeout.IdleStateHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

@Slf4j
@RequiredArgsConstructor
public class HttpProxyServerInstance implements ServerListener, AutoCloseable {

    protected final ProxyAuthService authService;
    protected final ProxyMetrics metrics;
    private final ProxyProperties properties;
    protected final OutboundConnector outboundConnector;
    protected final HttpRequestHeaderService requestHeaderService;
    protected final UserConnectionLog connectionLog;
    private final ProxyAllowCatalog allowCatalog;
    private final DecoySite decoySite;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;

    protected String scheme() {
        return "HTTP proxy";
    }

    protected HttpProxyClientHandler newClientHandler() {
        return new HttpProxyClientHandler(authService, metrics, outboundConnector, requestHeaderService, connectionLog);
    }

    public synchronized void start(String bindHost, int port) throws InterruptedException {
        stop();
        bossGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        workerGroup = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());
        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.AUTO_READ, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(new DecoyAllowHandler(allowCatalog, decoySite));
                        configureTransport(ch);
                        ch.pipeline().addLast(new IdleStateHandler(0, 0, properties.getIdleTimeoutSeconds(), TimeUnit.SECONDS));
                        ch.pipeline().addLast(new IdleCloseHandler());
                        ch.pipeline().addLast(new HttpServerCodec());
                        ch.pipeline().addLast(new HttpObjectAggregator(properties.getHttpMaxContentLengthBytes()));
                        ch.pipeline().addLast(new DecoyPageHandler(decoySite));
                        ch.pipeline().addLast(newClientHandler());
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                    }
                });
        serverChannel = bootstrap.bind(new InetSocketAddress(bindHost, port)).sync().channel();
        log.info("{} listening on {}:{}", scheme(), bindHost, port);
    }

    /**
     * Plain HTTP adds nothing. HTTPS overrides this and inserts TLS first.
     */
    protected void configureTransport(SocketChannel ch) {
    }

    @Override
    public synchronized boolean isRunning() {
        return serverChannel != null && serverChannel.isActive();
    }

    @Override
    public synchronized void close() {
        stop();
    }

    @Override
    public synchronized void stop() {
        if (serverChannel != null) {
            try {
                serverChannel.close().syncUninterruptibly();
            } catch (Exception ignored) {
            }
            serverChannel = null;
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
            bossGroup = null;
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
            workerGroup = null;
        }
    }
}
