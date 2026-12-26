package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.ServerListener;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.service.ProxyAllowCatalog;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import io.netty.util.concurrent.ImmediateEventExecutor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class WebProxyRuntime implements ServerListener {
    private final ProxyAuthService auth;
    private final ProxyMetrics metrics;
    private final ProxyAllowCatalog networks;
    private final OutboundConnector connector;
    private volatile Channel listener;
    private EventLoopGroup io;
    private DefaultEventExecutorGroup workers;
    private ChannelGroup clients;

    @Override
    public String getProtocol() {
        return "Web Proxy";
    }

    @Override
    public boolean isRunning() {
        Channel current = listener;
        return current != null && current.isActive();
    }

    public synchronized void start(AppSettings settings) throws Exception {
        stop();
        WebProxyTls tls = WebProxyTls.create(settings);
        var http = new WebProxyHttp(settings, tls, auth, metrics);
        io = new MultiThreadIoEventLoopGroup(2, NioIoHandler.newFactory());
        workers = new DefaultEventExecutorGroup(4);
        clients = new DefaultChannelGroup(ImmediateEventExecutor.INSTANCE, true);
        try {
            listener = new ServerBootstrap().group(io).channel(NioServerSocketChannel.class)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            if (!networks.allows(ch.remoteAddress().getAddress()) || !clients.add(ch)) {
                                ch.close();
                                return;
                            }
                            var pipeline = ch.pipeline();
                            if (tls.outer() != null) {
                                pipeline.addLast(tls.outer().newHandler(ch.alloc()));
                            }
                            pipeline.addLast(new ReadTimeoutHandler(300),
                                    new HttpServerCodec(), new HttpObjectAggregator(16384));
                            pipeline.addLast(workers, "authorization", http);
                            pipeline.addLast(new WebSocketServerProtocolHandler("/wisp/", null, false, 1048576),
                                    new WebSocketFrameAggregator(1048576), new WispEndpoint.Upgrade(tls.inner()));
                            pipeline.addLast(workers, "endpoint", new WispEndpoint(connector, metrics, http.script));
                        }
                    }).bind(settings.getWebProxyBindHost(), settings.getWebProxyPort()).sync().channel();
        } catch (Exception ex) {
            stop();
            throw ex;
        }
    }

    @Override
    public synchronized void stop() {
        if (listener != null) {
            listener.close().awaitUninterruptibly();
            listener = null;
        }
        if (clients != null) {
            clients.close().awaitUninterruptibly();
        }
        if (workers != null) {
            // Channel close completes before Netty has finished dispatching pipeline teardown events.
            workers.shutdownGracefully(250, 15000, TimeUnit.MILLISECONDS).awaitUninterruptibly();
            workers = null;
        }
        if (io != null) {
            io.shutdownGracefully(0, 5, TimeUnit.SECONDS).awaitUninterruptibly();
            io = null;
        }
        clients = null;
    }
}
