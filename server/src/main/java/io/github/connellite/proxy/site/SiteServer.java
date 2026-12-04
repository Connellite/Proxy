package io.github.connellite.proxy.site;

import io.github.connellite.proxy.ServerListener;
import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.proxy.IdleCloseHandler;
import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Ends TLS for published sites with the certificate chosen by SNI and forwards plain HTTP to each upstream.
 * Upstream names resolve with the operating system resolver, off the event loop.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SiteServer implements ServerListener {

    private final SiteCatalog catalog;
    private final ProxyProperties properties;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private ExecutorService resolver;
    private Channel serverChannel;

    @Override
    public synchronized boolean isRunning() {
        return serverChannel != null && serverChannel.isActive();
    }

    @Override
    public String getProtocol() {
        return "HTTPS site";
    }

    public synchronized void start(String bindHost, int port) throws InterruptedException {
        stop();
        bossGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        workerGroup = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());
        resolver = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "site-resolver");
            thread.setDaemon(true);
            return thread;
        });
        ExecutorService names = resolver;
        try {
            serverChannel = new ServerBootstrap().group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline().addLast(new IdleStateHandler(0, 0, properties.getIdleTimeoutSeconds(), TimeUnit.SECONDS));
                            ch.pipeline().addLast(new IdleCloseHandler());
                            ch.pipeline().addLast(new SiteSniHandler(catalog));
                            ch.pipeline().addLast(SiteHandler.serverCodec());
                            ch.pipeline().addLast(new SiteHandler(properties, names));
                            QuietCloseHandlerAdapter.installLast(ch.pipeline());
                        }
                    })
                    .bind(new InetSocketAddress(bindHost, port)).sync().channel();
        } catch (Exception ex) {
            // bind() rethrows BindException undeclared; the groups must not outlive a failed start.
            stop();
            throw ex;
        }
        log.info("HTTPS sites listening on {}:{}", bindHost, port);
    }

    @Override
    public synchronized void stop() {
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
        if (resolver != null) {
            resolver.shutdownNow();
            resolver = null;
        }
    }
}
