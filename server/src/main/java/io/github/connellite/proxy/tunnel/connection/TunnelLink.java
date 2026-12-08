package io.github.connellite.proxy.tunnel.connection;

import io.github.connellite.proxy.tunnel.TunnelFingerprint;
import io.github.connellite.proxy.tunnel.TunnelFrames;

import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.RelayHandler;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * One station. It dials the relay, and either listens on the local ssh port or dials the local sshd,
 * depending on which side asked for the bridge.
 */
@Slf4j
public final class TunnelLink {

    private final SslContext ssl;
    private final String token;
    private final String uuid;
    private final String listenHost;
    private final int listenPort;
    private final EventLoopGroup group;
    private final Queue<Channel> accepted = new ArrayDeque<>();
    private final Set<Channel> locals = ConcurrentHashMap.newKeySet();
    private final List<String> watched = new ArrayList<>();

    private volatile boolean running;
    private volatile boolean helloOk;
    private volatile boolean helloFailed;
    private volatile boolean listening;
    private volatile boolean bridged;
    private volatile int role;
    private volatile String activePeer = "";
    private volatile String incomingPeer = "";
    private volatile String autoPeer = "";
    private volatile String relayHost = "";
    private volatile int relayPort;
    private volatile String dialHost = "127.0.0.1";
    private volatile int dialPort = 22;
    private long backoffMs = 1000L;
    private Channel control;
    private Channel localServer;

    public TunnelLink(SslContext ssl, String token, String uuid, TunnelEnds ends) {
        TunnelEnds local = ends == null ? TunnelEnds.production() : ends;
        this.ssl = ssl;
        this.token = token == null ? "" : token;
        this.uuid = uuid;
        this.listenHost = local.visitorHost();
        this.listenPort = local.visitorPort();
        this.dialHost = local.agentHost();
        this.dialPort = local.agentPort();
        this.group = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
    }

    public static SslContext clientSsl(String fingerprint) throws Exception {
        return SslContextBuilder.forClient()
                .trustManager(TunnelFingerprint.trust(fingerprint))
                .endpointIdentificationAlgorithm(null)
                .build();
    }

    public void start(String host, int port) {
        relayHost = host;
        relayPort = port;
        running = true;
        helloFailed = false;
        backoffMs = 1000L;
        scheduleConnect(0L);
    }

    public void close() {
        running = false;
        Channel current = control;
        if (current != null) {
            current.close();
        }
        closeLocal();
        group.shutdownGracefully(0, 1, TimeUnit.SECONDS);
    }

    public void watch(List<String> uuids) {
        synchronized (watched) {
            watched.clear();
            if (uuids != null) {
                watched.addAll(uuids);
            }
        }
        if (helloOk) {
            send(TunnelFrames.WATCH, TunnelFrames.watch(copyWatch()));
        }
    }

    public void setAutoPeer(String uuid) {
        autoPeer = uuid == null ? "" : uuid;
    }

    public void requestConnect(String peer) {
        if (peer == null || peer.isEmpty()) {
            return;
        }
        send(TunnelFrames.CONNECT, TunnelFrames.oneUuid(peer));
    }

    public void requestDisconnect() {
        String peer = activePeer;
        bridged = false;
        role = 0;
        activePeer = "";
        closeLocal();
        if (peer != null && !peer.isEmpty()) {
            send(TunnelFrames.DISCONNECT, TunnelFrames.oneUuid(peer));
        }
    }

    public boolean helloOk() {
        return helloOk;
    }

    public boolean helloFailed() {
        return helloFailed;
    }

    public boolean listening() {
        return listening;
    }

    public int localPort() {
        Channel server = localServer;
        if (server == null || !(server.localAddress() instanceof InetSocketAddress address)) {
            return 0;
        }
        return address.getPort();
    }

    public String activePeer() {
        return activePeer == null ? "" : activePeer;
    }

    public String incomingPeer() {
        return incomingPeer == null ? "" : incomingPeer;
    }

    public int role() {
        return role;
    }

    public boolean running() {
        return running && helloOk;
    }

    private void scheduleConnect(long delayMs) {
        group.schedule(() -> {
            if (!running || helloFailed) {
                return;
            }
            connectOnce();
        }, delayMs, TimeUnit.MILLISECONDS);
    }

    private void connectOnce() {
        Bootstrap bootstrap = new Bootstrap().group(group)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, true)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast("ssl", ssl.newHandler(ch.alloc(), relayHost, relayPort));
                        ch.pipeline().addLast("frame", new LengthFieldBasedFrameDecoder(TunnelFrames.MAX_BODY, 0, 4, 0, 4));
                        ch.pipeline().addLast("tunnel", new ControlHandler());
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                    }
                });
        bootstrap.connect(relayHost, relayPort).addListener(future -> {
            if (!future.isSuccess()) {
                scheduleReconnect();
            }
        });
    }

    private void scheduleReconnect() {
        if (!running || helloFailed) {
            return;
        }
        long delay = backoffMs;
        backoffMs = Math.min(30_000L, backoffMs * 2);
        scheduleConnect(delay);
    }

    private void send(int type, byte[] body) {
        Channel channel = control;
        if (channel == null || !channel.isActive()) {
            return;
        }
        channel.eventLoop().execute(() -> {
            if (!channel.isActive()) {
                return;
            }
            ByteBuf buf = channel.alloc().buffer();
            TunnelFrames.encode(buf, type, body);
            channel.writeAndFlush(buf);
        });
    }

    private List<String> copyWatch() {
        synchronized (watched) {
            return new ArrayList<>(watched);
        }
    }

    private void bindLocal(String host, int port) {
        closeLocal();
        ServerBootstrap bootstrap = new ServerBootstrap().group(group)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.AUTO_READ, false)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.config().setAutoRead(false);
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                        accepted.add(ch);
                        locals.add(ch);
                        ch.closeFuture().addListener(closed -> locals.remove(ch));
                        send(TunnelFrames.OPEN_STREAM, TunnelFrames.openStream(0, ""));
                        ch.eventLoop().schedule(() -> {
                            if (accepted.contains(ch)) {
                                accepted.remove(ch);
                                ch.close();
                            }
                        }, 15, TimeUnit.SECONDS);
                    }
                });
        bootstrap.bind(host, port).addListener((ChannelFutureListener) future -> {
            if (!future.isSuccess()) {
                listening = false;
                log.warn("SSH bridge listen failed on {}:{}: {}", host, port, Objects.toString(future.cause(), ""));
                return;
            }
            localServer = future.channel();
            listening = true;
            log.info("SSH bridge ssh listening on {}:{}", host, localPort());
        });
    }

    private void closeLocal() {
        listening = false;
        Channel server = localServer;
        localServer = null;
        if (server != null) {
            server.close();
        }
        Channel pending;
        while ((pending = accepted.poll()) != null) {
            pending.close();
        }
        for (Channel local : locals) {
            local.close();
        }
        locals.clear();
    }

    private void openData(long streamId, Channel other) {
        Bootstrap bootstrap = new Bootstrap().group(group)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, true)
                .option(ChannelOption.AUTO_READ, false)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast("ssl", ssl.newHandler(ch.alloc(), relayHost, relayPort));
                        ch.pipeline().addLast("frame", new LengthFieldBasedFrameDecoder(TunnelFrames.MAX_BODY, 0, 4, 0, 4));
                        ch.pipeline().addLast("tunnel", new DataHandler(other));
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                    }
                });
        bootstrap.connect(relayHost, relayPort).addListener((ChannelFutureListener) future -> {
            if (!future.isSuccess()) {
                other.close();
                return;
            }
            Channel channel = future.channel();
            channel.writeAndFlush(TunnelFrames.encode(channel.alloc().buffer(), TunnelFrames.STREAM_HELLO,
                    TunnelFrames.streamHello(token, uuid, streamId)));
        });
    }

    private void dialAgent(long streamId, String host, int port) {
        Bootstrap bootstrap = new Bootstrap().group(group)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, true)
                .option(ChannelOption.AUTO_READ, false)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.config().setAutoRead(false);
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                    }
                });
        bootstrap.connect(host, port).addListener((ChannelFutureListener) future -> {
            if (!future.isSuccess()) {
                log.warn("SSH bridge could not dial sshd {}:{}: {}", host, port, Objects.toString(future.cause(), ""));
                return;
            }
            log.info("SSH bridge dialed sshd {}:{}", host, port);
            openData(streamId, future.channel());
        });
    }

    private final class ControlHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            control = ctx.channel();
            send(TunnelFrames.HELLO, TunnelFrames.hello(token, uuid));
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ByteBuf buf = (ByteBuf) msg;
            try {
                if (!buf.isReadable()) {
                    return;
                }
                int type = buf.readUnsignedByte();
                switch (type) {
                    case TunnelFrames.HELLO_OK -> {
                        log.info("SSH bridge client online");
                        onHelloOk();
                    }
                    case TunnelFrames.HELLO_FAIL -> {
                        helloFailed = true;
                        helloOk = false;
                        log.info("SSH bridge client rejected by the relay");
                        ctx.close();
                    }
                    case TunnelFrames.PING -> send(TunnelFrames.PONG, null);
                    case TunnelFrames.PONG -> { }
                    case TunnelFrames.PEER -> onPeer(buf);
                    case TunnelFrames.CONNECT_OK -> onConnectOk(buf);
                    case TunnelFrames.CONNECT_OFFLINE -> onOffline(buf);
                    case TunnelFrames.DISCONNECT -> {
                        incomingPeer = "";
                        role = 0;
                    }
                    case TunnelFrames.OPEN_STREAM -> onOpenStream(buf);
                    default -> ctx.close();
                }
            } catch (RuntimeException ex) {
                log.debug("Tunnel client frame was dropped: {}", ex.toString());
                ctx.close();
            } finally {
                buf.release();
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            if (control == ctx.channel()) {
                if (helloOk) {
                    log.info("SSH bridge client disconnected");
                }
                control = null;
                helloOk = false;
                bridged = false;
                role = 0;
                activePeer = "";
                incomingPeer = "";
                closeLocal();
                scheduleReconnect();
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            QuietCloseHandlerAdapter.handle(ctx, cause);
        }
    }

    private void onHelloOk() {
        helloOk = true;
        helloFailed = false;
        backoffMs = 1000L;
        send(TunnelFrames.WATCH, TunnelFrames.watch(copyWatch()));
        String auto = autoPeer;
        if (auto != null && !auto.isEmpty() && !bridged) {
            // The relay answers WATCH with the peer's current state, which sends CONNECT.
        }
    }

    private void onPeer(ByteBuf buf) {
        String peer = TunnelFrames.readString(buf);
        boolean online = buf.readByte() == 1;
        if (!online && peer.equals(activePeer)) {
            bridged = false;
            role = 0;
            activePeer = "";
            closeLocal();
        }
        if (!online && peer.equals(incomingPeer)) {
            incomingPeer = "";
            role = 0;
        }
        if (online && peer.equals(autoPeer) && !bridged) {
            requestConnect(peer);
        }
    }

    private void onConnectOk(ByteBuf buf) {
        int assigned = buf.readUnsignedByte();
        String peer = TunnelFrames.readString(buf);
        role = assigned;
        if (assigned == TunnelFrames.ROLE_VISITOR) {
            log.info("SSH bridge this station listens for {}", peer);
            incomingPeer = "";
            activePeer = peer;
            bridged = true;
            bindLocal(listenHost, listenPort);
        } else if (assigned == TunnelFrames.ROLE_AGENT) {
            log.info("SSH bridge this station dials sshd for {}", peer);
            closeLocal();
            activePeer = "";
            bridged = false;
            incomingPeer = peer;
        }
    }

    private void onOffline(ByteBuf buf) {
        String peer = TunnelFrames.readString(buf);
        if (peer.equals(activePeer) || peer.equals(autoPeer)) {
            log.info("SSH bridge peer {} is offline", peer);
            bridged = false;
            if (peer.equals(activePeer)) {
                activePeer = "";
                role = 0;
                closeLocal();
            }
        }
    }

    private void onOpenStream(ByteBuf buf) {
        long id = buf.readLong();
        TunnelFrames.readString(buf);
        if (id <= 0) {
            return;
        }
        if (role == TunnelFrames.ROLE_VISITOR) {
            Channel local = accepted.poll();
            if (local == null) {
                return;
            }
            openData(id, local);
        } else if (role == TunnelFrames.ROLE_AGENT) {
            dialAgent(id, dialHost, dialPort);
        }
    }

    private static final class DataHandler extends ChannelInboundHandlerAdapter {
        private final Channel other;

        private DataHandler(Channel other) {
            this.other = other;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ByteBuf buf = (ByteBuf) msg;
            try {
                if (!buf.isReadable()) {
                    return;
                }
                int type = buf.readUnsignedByte();
                if (type != TunnelFrames.STREAM_READY) {
                    ctx.close();
                    other.close();
                    return;
                }
                ctx.pipeline().remove("frame");
                ctx.pipeline().remove(this);
                ctx.pipeline().addLast(new RelayHandler(other, null));
                other.pipeline().addLast(new RelayHandler(ctx.channel(), null));
                QuietCloseHandlerAdapter.installLast(ctx.pipeline());
                QuietCloseHandlerAdapter.installLast(other.pipeline());
                ctx.channel().config().setAutoRead(false);
                other.config().setAutoRead(false);
                ctx.channel().read();
                other.read();
            } finally {
                buf.release();
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            other.close();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            QuietCloseHandlerAdapter.handle(ctx, cause);
            other.close();
        }
    }
}
