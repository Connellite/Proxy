package io.github.connellite.proxy.tunnel.connection;

import io.github.connellite.proxy.tunnel.TunnelFingerprint;
import io.github.connellite.proxy.tunnel.TunnelFrames;
import io.github.connellite.proxy.tunnel.clipboard.AwtClipboardAccess;
import io.github.connellite.proxy.tunnel.clipboard.ClipboardAccess;
import io.github.connellite.proxy.tunnel.clipboard.ClipboardFormats;
import io.github.connellite.proxy.tunnel.clipboard.ClipboardSession;
import io.github.connellite.proxy.tunnel.clipboard.ClipboardStreamPipe;

import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.RelayHandler;
import io.github.connellite.proxy.util.AllowNetworks;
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

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One station. It dials the relay. The side that asked for the bridge listens on each forward.
 * The other side dials the named target only when the address is on its dial allow list.
 */
@Slf4j
public final class TunnelLink {

    private final SslContext ssl;
    private final String token;
    private final String uuid;
    private final EventLoopGroup group;
    private final Map<Long, Channel> pending = new ConcurrentHashMap<>();
    private final Set<Channel> locals = ConcurrentHashMap.newKeySet();
    private final List<Channel> servers = new ArrayList<>();
    private final List<String> watched = new ArrayList<>();
    private final AtomicLong marks = new AtomicLong();
    private final AtomicInteger generation = new AtomicInteger();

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
    private volatile List<ForwardBinding> forwards = List.of();
    private volatile AllowNetworks dialAllow = AllowNetworks.nobody();
    private volatile String stationPassword = "";
    private volatile Map<String, String> peerPasswords = Map.of();
    private volatile String deniedPeer = "";
    private volatile AtomicIntegerArray boundPorts = new AtomicIntegerArray(0);
    private volatile boolean clipboardEnabled;
    private volatile ClipboardAccess clipboardAccess = AwtClipboardAccess.shared();
    private volatile ClipboardSession clipboard;
    private final ScheduledExecutorService desktop = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "tunnel-clipboard");
        thread.setDaemon(true);
        return thread;
    });
    private ScheduledFuture<?> clipboardPoll;
    private final Map<Long, ClipboardStreamPipe> clipboardByMark = new ConcurrentHashMap<>();
    private volatile ClipboardStreamPipe agentClipboardPipe;
    private ScheduledFuture<?> agentClipboardTimeout;
    private final Set<Channel> clipboardChannels = ConcurrentHashMap.newKeySet();
    private long backoffMs = 1000L;
    private Channel control;

    public TunnelLink(SslContext ssl, String token, String uuid, List<ForwardBinding> forwards, AllowNetworks dialAllow,
                      String stationPassword) {
        this.ssl = ssl;
        this.token = token == null ? "" : token;
        this.uuid = uuid;
        this.forwards = forwards == null ? List.of() : List.copyOf(forwards);
        this.dialAllow = dialAllow == null ? AllowNetworks.nobody() : dialAllow;
        this.stationPassword = stationPassword == null ? "" : stationPassword;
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

    public void setClipboardAccess(ClipboardAccess access) {
        clipboardAccess = access == null ? AwtClipboardAccess.shared() : access;
        if (clipboard != null) {
            group.execute(this::startClipboard);
        }
    }

    public void setClipboardEnabled(boolean enabled) {
        clipboardEnabled = enabled;
        group.execute(() -> {
            if (clipboardEnabled && bridgedRole()) {
                startClipboard();
            } else {
                stopClipboard();
            }
        });
    }

    /** Writes one control frame. An unknown type is closed by the relay. */
    public void writeControl(int type, byte[] body) {
        send(type, body);
    }

    public boolean clipboardOffered() {
        ClipboardSession session = clipboard;
        return session != null && session.offered();
    }

    public boolean clipboardSettled() {
        ClipboardSession session = clipboard;
        return session != null && session.settled();
    }

    public void close() {
        running = false;
        stopClipboard();
        Channel current = control;
        if (current != null) {
            current.close();
        }
        closeLocal();
        desktop.shutdownNow();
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

    public void setForwards(List<ForwardBinding> rows) {
        forwards = rows == null ? List.of() : List.copyOf(rows);
        if (role == TunnelFrames.ROLE_VISITOR) {
            bindAll();
        }
    }

    public void setDialAllow(AllowNetworks allow) {
        dialAllow = allow == null ? AllowNetworks.nobody() : allow;
    }

    public void setPeerPasswords(Map<String, String> passwords) {
        peerPasswords = passwords == null ? Map.of() : Map.copyOf(passwords);
    }

    public void setStationPassword(String password) {
        stationPassword = password == null ? "" : password;
        if (helloOk) {
            send(TunnelFrames.STATION_PASSWORD, TunnelFrames.oneUuid(stationPassword));
        }
    }

    public void requestConnect(String peer) {
        String stored = peer == null ? null : peerPasswords.get(peer);
        requestConnect(peer, stored == null ? "" : stored);
    }

    public void requestConnect(String peer, String password) {
        if (peer == null || peer.isEmpty()) {
            return;
        }
        deniedPeer = "";
        send(TunnelFrames.CONNECT, TunnelFrames.connect(peer, password));
    }

    public void requestDisconnect() {
        String peer = activePeer;
        bridged = false;
        role = 0;
        activePeer = "";
        stopClipboard();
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
        return localPort(0);
    }

    public int localPort(int index) {
        AtomicIntegerArray ports = boundPorts;
        if (index < 0 || index >= ports.length()) {
            return 0;
        }
        return ports.get(index);
    }

    public String activePeer() {
        return activePeer == null ? "" : activePeer;
    }

    public String incomingPeer() {
        return incomingPeer == null ? "" : incomingPeer;
    }

    public String deniedPeer() {
        return deniedPeer == null ? "" : deniedPeer;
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

    private void bindAll() {
        int ticket = closeLocal();
        List<ForwardBinding> rows = forwards;
        AtomicIntegerArray ports = new AtomicIntegerArray(rows.size());
        boundPorts = ports;
        for (int i = 0; i < rows.size(); i++) {
            bindOne(ticket, ports, i, rows.get(i));
        }
    }

    private void bindOne(int ticket, AtomicIntegerArray ports, int index, ForwardBinding forward) {
        ServerBootstrap bootstrap = new ServerBootstrap().group(group)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.AUTO_READ, false)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.config().setAutoRead(false);
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                        long mark = marks.incrementAndGet();
                        pending.put(mark, ch);
                        locals.add(ch);
                        ch.closeFuture().addListener(closed -> {
                            locals.remove(ch);
                            pending.remove(mark, ch);
                        });
                        send(TunnelFrames.OPEN_STREAM, TunnelFrames.openStream(
                                0, mark, forward.targetHost(), forward.targetPort()));
                        ch.eventLoop().schedule(() -> {
                            if (pending.remove(mark, ch)) {
                                ch.close();
                            }
                        }, 15, TimeUnit.SECONDS);
                    }
                });
        bootstrap.bind(forward.listenHost(), forward.listenPort()).addListener((ChannelFutureListener) future -> {
            if (ticket != generation.get()) {
                if (future.isSuccess()) {
                    future.channel().close();
                }
                return;
            }
            if (!future.isSuccess()) {
                log.warn("SSH bridge listen failed on {}:{}: {}", forward.listenHost(), forward.listenPort(),
                        Objects.toString(future.cause(), ""));
                return;
            }
            InetSocketAddress address = (InetSocketAddress) future.channel().localAddress();
            ports.set(index, address.getPort());
            synchronized (servers) {
                servers.add(future.channel());
            }
            listening = true;
            log.info("SSH bridge listening on {}:{} for {}:{}", forward.listenHost(), address.getPort(),
                    forward.targetHost(), forward.targetPort());
        });
    }

    private int closeLocal() {
        int ticket = generation.incrementAndGet();
        listening = false;
        boundPorts = new AtomicIntegerArray(0);
        List<Channel> open;
        synchronized (servers) {
            open = new ArrayList<>(servers);
            servers.clear();
        }
        for (Channel server : open) {
            server.close();
        }
        for (Channel channel : pending.values()) {
            channel.close();
        }
        pending.clear();
        for (Channel local : locals) {
            local.close();
        }
        locals.clear();
        return ticket;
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
                log.warn("SSH bridge could not dial {}:{}: {}", host, port, Objects.toString(future.cause(), ""));
                return;
            }
            log.info("SSH bridge dialed {}:{}", host, port);
            openData(streamId, future.channel());
        });
    }

    private final class ControlHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            control = ctx.channel();
            send(TunnelFrames.HELLO, TunnelFrames.hello(token, uuid, stationPassword));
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
                    case TunnelFrames.CONNECT_DENIED -> onDenied(buf);
                    case TunnelFrames.DISCONNECT -> {
                        incomingPeer = "";
                        role = 0;
                        stopClipboard();
                    }
                    case TunnelFrames.OPEN_STREAM -> onOpenStream(buf);
                    case TunnelFrames.CLIPBOARD_FORMAT_LIST, TunnelFrames.CLIPBOARD_DATA_REQUEST,
                            TunnelFrames.CLIPBOARD_DATA_RESPONSE, TunnelFrames.CLIPBOARD_DATA_BEGIN,
                            TunnelFrames.CLIPBOARD_DATA_END -> onClipboard(type, buf);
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
                stopClipboard();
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
            stopClipboard();
            closeLocal();
        }
        if (!online && peer.equals(incomingPeer)) {
            incomingPeer = "";
            role = 0;
            stopClipboard();
        }
        if (online && peer.equals(autoPeer) && !bridged) {
            requestConnect(peer);
        }
    }

    private void onConnectOk(ByteBuf buf) {
        int assigned = buf.readUnsignedByte();
        String peer = TunnelFrames.readString(buf);
        deniedPeer = "";
        role = assigned;
        if (assigned == TunnelFrames.ROLE_VISITOR) {
            log.info("SSH bridge this station listens for {}", peer);
            incomingPeer = "";
            activePeer = peer;
            bridged = true;
            bindAll();
        } else if (assigned == TunnelFrames.ROLE_AGENT) {
            log.info("SSH bridge this station dials for {}", peer);
            closeLocal();
            activePeer = "";
            bridged = false;
            incomingPeer = peer;
        }
        startClipboard();
    }

    private void onDenied(ByteBuf buf) {
        String peer = TunnelFrames.readString(buf);
        log.info("SSH bridge password rejected for {}", peer);
        deniedPeer = peer;
        if (peer.equals(activePeer)) {
            bridged = false;
            role = 0;
            activePeer = "";
            stopClipboard();
            closeLocal();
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
                stopClipboard();
                closeLocal();
            }
        }
    }

    private void onOpenStream(ByteBuf buf) {
        TunnelFrames.OpenStream request = TunnelFrames.readOpenStream(buf);
        if (request.id() <= 0) {
            return;
        }
        if (role == TunnelFrames.ROLE_VISITOR) {
            ClipboardStreamPipe pipe = clipboardByMark.remove(request.mark());
            if (pipe != null) {
                openClipboardData(request.id(), pipe);
                return;
            }
            Channel local = pending.remove(request.mark());
            if (local == null) {
                return;
            }
            openData(request.id(), local);
        } else if (role == TunnelFrames.ROLE_AGENT) {
            if (ClipboardFormats.isMagic(request.host(), request.port())) {
                attachAgentClipboard(request.id());
                return;
            }
            if (!dialAllowed(request.host(), request.port())) {
                log.info("SSH bridge refused to dial {}:{}: address is not allowed", request.host(), request.port());
                return;
            }
            dialAgent(request.id(), request.host(), request.port());
        }
    }

    private boolean dialAllowed(String host, int port) {
        if (host == null || host.isBlank() || port < 1 || port > 65535) {
            return false;
        }
        AllowNetworks allow = dialAllow;
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (Exception ex) {
            return false;
        }
        if (addresses.length == 0) {
            return false;
        }
        for (InetAddress address : addresses) {
            if (!allow.allows(address)) {
                return false;
            }
        }
        return true;
    }

    private boolean bridgedRole() {
        return role == TunnelFrames.ROLE_VISITOR || role == TunnelFrames.ROLE_AGENT;
    }

    private void onClipboard(int type, ByteBuf buf) {
        ClipboardSession session = clipboard;
        if (session != null) {
            session.onFrame(type, buf);
        }
    }

    private synchronized void startClipboard() {
        stopClipboard();
        if (!running || !clipboardEnabled || !bridgedRole()) {
            return;
        }
        ClipboardAccess access = clipboardAccess == null ? AwtClipboardAccess.shared() : clipboardAccess;
        ClipboardSession session = new ClipboardSession(access, new ClipboardWire(), group, desktop,
                role == TunnelFrames.ROLE_VISITOR);
        clipboard = session;
        session.start();
        clipboardPoll = desktop.scheduleWithFixedDelay(session::poll, 0, 200, TimeUnit.MILLISECONDS);
    }

    private synchronized void stopClipboard() {
        ScheduledFuture<?> poll = clipboardPoll;
        clipboardPoll = null;
        if (poll != null) {
            poll.cancel(false);
        }
        ClipboardSession session = clipboard;
        clipboard = null;
        if (session != null) {
            session.stop();
        }
        for (ClipboardStreamPipe pipe : clipboardByMark.values()) {
            pipe.fail(new IOException("clipboard stopped"));
        }
        clipboardByMark.clear();
        ClipboardStreamPipe agentPipe = takeAgentClipboard();
        if (agentPipe != null) {
            agentPipe.fail(new IOException("clipboard stopped"));
        }
        for (Channel channel : clipboardChannels) {
            channel.close();
        }
        clipboardChannels.clear();
    }

    private void clipboardTransfer(ClipboardStreamPipe pipe) {
        if (role == TunnelFrames.ROLE_VISITOR) {
            long mark = marks.incrementAndGet();
            clipboardByMark.put(mark, pipe);
            send(TunnelFrames.OPEN_STREAM, TunnelFrames.openStream(0, mark, ClipboardFormats.HOST, ClipboardFormats.PORT));
            group.schedule(() -> {
                ClipboardStreamPipe pendingPipe = clipboardByMark.remove(mark);
                if (pendingPipe != null) {
                    pendingPipe.fail(new IOException("clipboard stream timed out"));
                }
            }, 15, TimeUnit.SECONDS);
            return;
        }
        if (role == TunnelFrames.ROLE_AGENT) {
            ClipboardStreamPipe previous = takeAgentClipboard();
            agentClipboardPipe = pipe;
            agentClipboardTimeout = group.schedule(() -> {
                if (agentClipboardPipe == pipe) {
                    agentClipboardPipe = null;
                    agentClipboardTimeout = null;
                    pipe.fail(new IOException("clipboard stream timed out"));
                }
            }, 15, TimeUnit.SECONDS);
            if (previous != null) {
                previous.fail(new IOException("clipboard stream replaced"));
            }
            return;
        }
        pipe.fail(new IOException("clipboard bridge is down"));
    }

    private ClipboardStreamPipe takeAgentClipboard() {
        if (agentClipboardTimeout != null) {
            agentClipboardTimeout.cancel(false);
            agentClipboardTimeout = null;
        }
        ClipboardStreamPipe pipe = agentClipboardPipe;
        agentClipboardPipe = null;
        return pipe;
    }

    private void attachAgentClipboard(long streamId) {
        ClipboardStreamPipe pipe = takeAgentClipboard();
        if (pipe != null) {
            openClipboardData(streamId, pipe);
        }
    }

    private void openClipboardData(long streamId, ClipboardStreamPipe pipe) {
        Bootstrap bootstrap = new Bootstrap().group(group)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, true)
                .option(ChannelOption.AUTO_READ, false)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast("ssl", ssl.newHandler(ch.alloc(), relayHost, relayPort));
                        ch.pipeline().addLast("tunnel", new ClipboardDataHandler(pipe));
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                    }
                });
        ChannelFuture connection = bootstrap.connect(relayHost, relayPort);
        pipe.attach(connection.channel());
        connection.addListener((ChannelFutureListener) future -> {
            if (!future.isSuccess()) {
                pipe.fail(future.cause());
                return;
            }
            Channel channel = future.channel();
            clipboardChannels.add(channel);
            channel.closeFuture().addListener(closed -> clipboardChannels.remove(channel));
            channel.writeAndFlush(TunnelFrames.encode(channel.alloc().buffer(), TunnelFrames.STREAM_HELLO,
                    TunnelFrames.streamHello(token, uuid, streamId)));
        });
    }

    private final class ClipboardWire implements ClipboardSession.Wire {
        @Override
        public void send(int type, byte[] body) {
            TunnelLink.this.send(type, body);
        }

        @Override
        public void transfer(ClipboardStreamPipe pipe) {
            clipboardTransfer(pipe);
        }
    }

    /**
     * Reads one length-prefixed {@code STREAM_READY}, then hands any bytes already buffered to the pipe.
     * A frame decoder would drop those bytes when it is removed.
     */
    private final class ClipboardDataHandler extends ChannelInboundHandlerAdapter {
        private final ClipboardStreamPipe pipe;
        private ByteBuf cumulation;
        private boolean ready;

        private ClipboardDataHandler(ClipboardStreamPipe pipe) {
            this.pipe = pipe;
        }

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            ctx.read();
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ByteBuf in = (ByteBuf) msg;
            if (cumulation == null) {
                cumulation = ctx.alloc().buffer(in.readableBytes());
                cumulation.writeBytes(in);
                in.release();
            } else if (cumulation.writableBytes() < in.readableBytes()) {
                ByteBuf grown = ctx.alloc().buffer(cumulation.readableBytes() + in.readableBytes());
                grown.writeBytes(cumulation);
                grown.writeBytes(in);
                cumulation.release();
                in.release();
                cumulation = grown;
            } else {
                cumulation.writeBytes(in);
                in.release();
            }
            if (cumulation.readableBytes() < 4) {
                ctx.read();
                return;
            }
            int frameLength = cumulation.getInt(cumulation.readerIndex());
            if (frameLength < 1 || frameLength > TunnelFrames.MAX_BODY) {
                pipe.fail(new IOException("clipboard handshake was rejected"));
                ctx.close();
                return;
            }
            if (cumulation.readableBytes() < 4 + frameLength) {
                ctx.read();
                return;
            }
            cumulation.skipBytes(4);
            int type = cumulation.readUnsignedByte();
            if (frameLength > 1) {
                cumulation.skipBytes(frameLength - 1);
            }
            if (type != TunnelFrames.STREAM_READY) {
                pipe.fail(new IOException("clipboard stream was not ready"));
                ctx.close();
                return;
            }
            ByteBuf prefix = cumulation.isReadable() ? cumulation.readRetainedSlice(cumulation.readableBytes()) : null;
            cumulation.release();
            cumulation = null;
            ready = true;
            ctx.pipeline().remove(this);
            pipe.start(ctx.channel(), prefix);
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            if (!ready) {
                pipe.fail(new IOException("clipboard stream closed"));
            }
        }

        @Override
        public void handlerRemoved(ChannelHandlerContext ctx) {
            if (cumulation != null) {
                cumulation.release();
                cumulation = null;
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            pipe.fail(cause);
            QuietCloseHandlerAdapter.handle(ctx, cause);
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
