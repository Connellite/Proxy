package io.github.connellite.proxy.tunnel.relay;

import io.github.connellite.proxy.tunnel.TunnelFrames;

import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.github.connellite.proxy.proxy.RelayHandler;
import io.github.connellite.proxy.util.AllowNetworks;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.AttributeKey;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Relay for two stations that dial out. It remembers who is online and splices a data connection
 * only after one station asks for the other's UUID.
 */
@Slf4j
public final class TunnelRelayHub {

    private static final AttributeKey<Control> CONTROL = AttributeKey.valueOf("tunnelControl");
    private static final long STREAM_TIMEOUT_MS = 15_000L;

    private final SslContext ssl;
    private final TunnelStationStore store;
    private final Object lock = new Object();
    private final Map<String, Control> controls = new ConcurrentHashMap<>();
    private final Map<Long, Stream> streams = new ConcurrentHashMap<>();
    private final Map<String, Set<Channel>> live = new ConcurrentHashMap<>();
    private final AtomicLong streamIds = new AtomicLong();

    private volatile Set<String> tokens = Set.of();
    private volatile AllowNetworks allows;
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;
    private int port;

    public TunnelRelayHub(SslContext ssl, Collection<String> tokens, AllowNetworks allows, TunnelStationStore store) {
        this.ssl = ssl;
        this.tokens = copyTokens(tokens);
        this.allows = allows == null ? AllowNetworks.everyone() : allows;
        this.store = store == null ? TunnelStationStore.NONE : store;
    }

    public synchronized void start(String bindHost, int bindPort) throws InterruptedException {
        stop();
        bossGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
        workerGroup = new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());
        serverChannel = new ServerBootstrap().group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast("allow", new AllowHandler());
                        ch.pipeline().addLast("ssl", ssl.newHandler(ch.alloc()));
                        ch.pipeline().addLast("frame", new LengthFieldBasedFrameDecoder(TunnelFrames.MAX_BODY, 0, 4, 0, 4));
                        ch.pipeline().addLast("tunnel", new FrameHandler());
                        QuietCloseHandlerAdapter.installLast(ch.pipeline());
                    }
                })
                .bind(new InetSocketAddress(bindHost, bindPort)).sync().channel();
        port = ((InetSocketAddress) serverChannel.localAddress()).getPort();
        log.info("SSH bridge relay listening on {}:{}", bindHost, port);
    }

    public synchronized void stop() {
        if (serverChannel != null) {
            serverChannel.close();
            serverChannel = null;
        }
        List<Channel> open = new ArrayList<>();
        for (Control control : controls.values()) {
            open.add(control.channel);
        }
        controls.clear();
        for (Stream stream : streams.values()) {
            if (stream.visitor != null) {
                open.add(stream.visitor);
            }
            if (stream.agent != null) {
                open.add(stream.agent);
            }
        }
        streams.clear();
        for (Set<Channel> channels : live.values()) {
            open.addAll(channels);
        }
        live.clear();
        for (Channel channel : open) {
            channel.close();
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully(0, 1, TimeUnit.SECONDS);
            bossGroup = null;
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully(0, 1, TimeUnit.SECONDS);
            workerGroup = null;
        }
    }

    public int port() {
        return port;
    }

    public void setAllows(AllowNetworks allows) {
        this.allows = allows == null ? AllowNetworks.everyone() : allows;
    }

    public void setTokens(Collection<String> tokens) {
        this.tokens = copyTokens(tokens);
    }

    public void removeToken(String token) {
        Set<String> next = new LinkedHashSet<>(tokens);
        next.remove(token);
        tokens = Set.copyOf(next);
        List<Control> drop = new ArrayList<>();
        for (Control control : controls.values()) {
            if (TunnelFrames.tokenEquals(token, control.admitted)) {
                drop.add(control);
            }
        }
        for (Control control : drop) {
            controls.remove(control.uuid, control);
            release(control);
            notifyWatchers(control.uuid, false);
            control.channel.close();
        }
    }

    private static Set<String> copyTokens(Collection<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(tokens);
    }

    private String admit(String presented) {
        for (String candidate : tokens) {
            if (TunnelFrames.tokenEquals(candidate, presented)) {
                return candidate;
            }
        }
        return null;
    }

    public Set<String> online() {
        return Set.copyOf(controls.keySet());
    }

    public boolean online(String uuid) {
        return controls.containsKey(uuid);
    }

    private void send(Channel channel, int type, byte[] body) {
        if (channel == null || !channel.isActive()) {
            return;
        }
        ByteBuf buf = channel.alloc().buffer();
        TunnelFrames.encode(buf, type, body);
        channel.writeAndFlush(buf);
    }

    private void onHello(Channel channel, ByteBuf body) {
        String presented = TunnelFrames.readString(body);
        String uuid = TunnelFrames.readString(body);
        String password = TunnelFrames.readString(body);
        String admitted = admit(presented);
        boolean isUuid = TunnelFrames.isUuid(uuid);
        if (admitted == null || !isUuid) {
            log.info("SSH bridge hello rejected, tokenAccepted={}, uuidOk={}", admitted != null, isUuid);
            send(channel, TunnelFrames.HELLO_FAIL, null);
            channel.close();
            return;
        }
        Control previous;
        Control control = new Control(uuid, channel, admitted, password);
        synchronized (lock) {
            previous = controls.put(uuid, control);
        }
        channel.attr(CONTROL).set(control);
        if (previous != null && previous.channel != channel) {
            log.info("SSH bridge station {} replaced its previous session", uuid);
            release(previous);
            previous.channel.close();
        }
        log.info("SSH bridge station online {}", uuid);
        try {
            store.remember(uuid);
        } catch (RuntimeException ex) {
            log.debug("Tunnel station was not stored: {}", ex.toString());
        }
        channel.pipeline().addBefore("frame", "idle", new IdleStateHandler(60, 30, 0, TimeUnit.SECONDS));
        channel.pipeline().addBefore("frame", "idleEvents", new IdleHandler());
        send(channel, TunnelFrames.HELLO_OK, null);
        notifyWatchers(uuid, true);
    }

    private void onWatch(Control control, ByteBuf body) {
        List<String> uuids = TunnelFrames.readWatch(body);
        control.watch.clear();
        control.watch.addAll(uuids);
        for (String uuid : uuids) {
            send(control.channel, TunnelFrames.PEER, TunnelFrames.peer(uuid, controls.containsKey(uuid) && !uuid.equals(control.uuid)));
        }
    }

    private void onConnect(Control visitor, ByteBuf body) {
        String agentUuid = TunnelFrames.readString(body);
        String password = TunnelFrames.readString(body);
        if (!TunnelFrames.isUuid(agentUuid) || agentUuid.equals(visitor.uuid)) {
            visitor.channel.close();
            return;
        }
        Control agent = controls.get(agentUuid);
        if (agent == null) {
            log.info("SSH bridge {} asked for {}, peer offline", visitor.uuid, agentUuid);
            send(visitor.channel, TunnelFrames.CONNECT_OFFLINE, TunnelFrames.oneUuid(agentUuid));
            return;
        }
        if (!passwordAccepted(agent, password)) {
            log.info("SSH bridge {} password rejected for {}", visitor.uuid, agentUuid);
            send(visitor.channel, TunnelFrames.CONNECT_DENIED, TunnelFrames.oneUuid(agentUuid));
            return;
        }
        if (visitor.role == TunnelFrames.ROLE_VISITOR && agentUuid.equals(visitor.peer)) {
            sendReady(visitor, agent);
            return;
        }
        release(visitor);
        release(agent);
        visitor.role = TunnelFrames.ROLE_VISITOR;
        visitor.peer = agentUuid;
        agent.role = TunnelFrames.ROLE_AGENT;
        agent.peer = visitor.uuid;
        sendReady(visitor, agent);
    }

    private void sendReady(Control visitor, Control agent) {
        log.info("SSH bridge {} listens, {} dials", visitor.uuid, agent.uuid);
        send(visitor.channel, TunnelFrames.CONNECT_OK, TunnelFrames.connectOk(TunnelFrames.ROLE_VISITOR, agent.uuid));
        send(agent.channel, TunnelFrames.CONNECT_OK, TunnelFrames.connectOk(TunnelFrames.ROLE_AGENT, visitor.uuid));
    }

    private void onStationPassword(Control control, ByteBuf body) {
        String password = TunnelFrames.readString(body);
        if (password.isEmpty() || password.length() > 128) {
            return;
        }
        control.password = password;
        log.info("SSH bridge station {} updated its password", control.uuid);
    }

    private static boolean passwordAccepted(Control agent, String password) {
        if (password == null || password.isEmpty() || agent.password == null || agent.password.isEmpty()) {
            return false;
        }
        return TunnelFrames.tokenEquals(agent.password, password);
    }

    private void onDisconnect(Control visitor, ByteBuf body) {
        String agentUuid = TunnelFrames.readString(body);
        if (visitor.role == TunnelFrames.ROLE_VISITOR && agentUuid.equals(visitor.peer)) {
            log.info("SSH bridge {} disconnected from {}", visitor.uuid, agentUuid);
            release(visitor);
        }
    }

    /** Clipboard bytes stay on the stations. The relay only copies the frame to the paired peer. */
    private void forwardClipboard(Control control, int type, ByteBuf body) {
        if (control.role == 0 || control.peer == null) {
            return;
        }
        Control other = controls.get(control.peer);
        if (other == null || other.channel == null || !other.channel.isActive() || !control.uuid.equals(other.peer)) {
            return;
        }
        byte[] payload = new byte[body.readableBytes()];
        body.readBytes(payload);
        send(other.channel, type, payload);
    }

    private void onOpenStream(Control visitor, ByteBuf body) {
        TunnelFrames.OpenStream request = TunnelFrames.readOpenStream(body);
        if (visitor.role != TunnelFrames.ROLE_VISITOR || visitor.peer == null) {
            return;
        }
        Control agent = controls.get(visitor.peer);
        if (agent == null || agent.channel == null || !agent.channel.isActive()) {
            return;
        }
        long id = streamIds.incrementAndGet();
        Stream stream = new Stream(id, visitor.uuid, agent.uuid);
        streams.put(id, stream);
        stream.timeout = visitor.channel.eventLoop().schedule(() -> expire(id), STREAM_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        send(visitor.channel, TunnelFrames.OPEN_STREAM, TunnelFrames.openStream(id, request.mark(), "", 0));
        send(agent.channel, TunnelFrames.OPEN_STREAM,
                TunnelFrames.openStream(id, 0, request.host(), request.port()));
    }

    private void onStreamHello(Channel channel, ByteBuf body) {
        String presented = TunnelFrames.readString(body);
        String uuid = TunnelFrames.readString(body);
        long id = body.readLong();
        if (admit(presented) == null) {
            channel.close();
            return;
        }
        Stream stream = streams.get(id);
        if (stream == null) {
            channel.close();
            return;
        }
        boolean visitor = uuid.equals(stream.visitorUuid);
        boolean agent = uuid.equals(stream.agentUuid);
        if (!visitor && !agent) {
            channel.close();
            return;
        }
        if (visitor) {
            stream.visitor = channel;
        } else {
            stream.agent = channel;
        }
        if (stream.visitor != null && stream.agent != null && !stream.spliced) {
            stream.spliced = true;
            if (stream.timeout != null) {
                stream.timeout.cancel(false);
            }
            streams.remove(id);
            track(stream.visitorUuid, stream.visitor);
            track(stream.visitorUuid, stream.agent);
            track(stream.agentUuid, stream.visitor);
            track(stream.agentUuid, stream.agent);
            splice(stream.visitor, stream.agent);
        }
    }

    private void splice(Channel left, Channel right) {
        AtomicInteger pending = new AtomicInteger(2);
        Runnable ready = () -> {
            if (pending.decrementAndGet() != 0) {
                return;
            }
            byte[] body = new byte[0];
            send(left, TunnelFrames.STREAM_READY, body);
            send(right, TunnelFrames.STREAM_READY, body);
            readRaw(left);
            readRaw(right);
        };
        // Drop the frame decoder before STREAM_READY. Otherwise a fast peer can push raw SSH
        // bytes into the decoder, which treats them as a length and closes the bridge.
        disarm(left, right, ready);
        disarm(right, left, ready);
    }

    private void disarm(Channel channel, Channel other, Runnable done) {
        Runnable task = () -> {
            channel.config().setAutoRead(false);
            if (channel.pipeline().get("frame") != null) {
                channel.pipeline().remove("frame");
            }
            if (channel.pipeline().get("tunnel") != null) {
                channel.pipeline().remove("tunnel");
            }
            channel.pipeline().addLast(new RelayHandler(other, null));
            QuietCloseHandlerAdapter.installLast(channel.pipeline());
            done.run();
        };
        if (channel.eventLoop().inEventLoop()) {
            task.run();
        } else {
            channel.eventLoop().execute(task);
        }
    }

    private void readRaw(Channel channel) {
        Runnable task = () -> {
            if (channel.isActive()) {
                channel.read();
            }
        };
        if (channel.eventLoop().inEventLoop()) {
            task.run();
        } else {
            channel.eventLoop().execute(task);
        }
    }

    private void expire(long id) {
        Stream stream = streams.remove(id);
        if (stream == null || stream.spliced) {
            return;
        }
        if (stream.visitor != null) {
            stream.visitor.close();
        }
        if (stream.agent != null) {
            stream.agent.close();
        }
    }

    private void release(Control control) {
        if (control.role == 0 || control.peer == null) {
            control.role = 0;
            control.peer = null;
            return;
        }
        Control other = controls.get(control.peer);
        int role = control.role;
        control.role = 0;
        control.peer = null;
        closeStreams(control.uuid);
        if (other == null) {
            return;
        }
        if (role == TunnelFrames.ROLE_VISITOR && control.uuid.equals(other.peer)) {
            other.role = 0;
            other.peer = null;
            send(other.channel, TunnelFrames.DISCONNECT, TunnelFrames.oneUuid(control.uuid));
        } else if (role == TunnelFrames.ROLE_AGENT && control.uuid.equals(other.peer)) {
            other.role = 0;
            other.peer = null;
            send(other.channel, TunnelFrames.PEER, TunnelFrames.peer(control.uuid, false));
        }
    }

    private void track(String uuid, Channel channel) {
        live.computeIfAbsent(uuid, key -> ConcurrentHashMap.newKeySet()).add(channel);
        channel.closeFuture().addListener(future -> {
            Set<Channel> channels = live.get(uuid);
            if (channels != null) {
                channels.remove(channel);
            }
        });
    }

    private void closeStreams(String uuid) {
        Set<Channel> channels = live.remove(uuid);
        if (channels != null) {
            for (Channel channel : channels) {
                channel.close();
            }
        }
        for (Stream stream : new ArrayList<>(streams.values())) {
            if (uuid.equals(stream.visitorUuid) || uuid.equals(stream.agentUuid)) {
                streams.remove(stream.id);
                if (stream.timeout != null) {
                    stream.timeout.cancel(false);
                }
                if (stream.visitor != null) {
                    stream.visitor.close();
                }
                if (stream.agent != null) {
                    stream.agent.close();
                }
            }
        }
    }

    private void notifyWatchers(String uuid, boolean online) {
        byte[] body = TunnelFrames.peer(uuid, online);
        for (Control control : controls.values()) {
            if (control.watch.contains(uuid) && !uuid.equals(control.uuid)) {
                send(control.channel, TunnelFrames.PEER, body);
            }
        }
    }

    private void controlClosed(Channel channel) {
        Control control = channel.attr(CONTROL).get();
        if (control == null) {
            return;
        }
        Control current = controls.get(control.uuid);
        if (current == null || current.channel != channel) {
            return;
        }
        controls.remove(control.uuid, current);
        release(current);
        notifyWatchers(control.uuid, false);
        log.info("SSH bridge station offline {}", control.uuid);
    }

    private final class AllowHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            InetSocketAddress remote = (InetSocketAddress) ctx.channel().remoteAddress();
            if (remote == null || remote.getAddress() == null || !allows.allows(remote.getAddress())) {
                log.info("SSH bridge relay dropped {}, not in the allow list", remote);
                ctx.close();
                return;
            }
            ctx.fireChannelActive();
        }
    }

    private final class IdleHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
            if (!(evt instanceof IdleStateEvent event)) {
                return;
            }
            if (event.state() == IdleState.READER_IDLE) {
                ctx.close();
            } else if (event.state() == IdleState.WRITER_IDLE) {
                send(ctx.channel(), TunnelFrames.PING, null);
            }
        }
    }

    private final class FrameHandler extends ChannelInboundHandlerAdapter {
        private boolean controlReady;

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ByteBuf buf = (ByteBuf) msg;
            try {
                if (!buf.isReadable()) {
                    return;
                }
                int type = buf.readUnsignedByte();
                if (!controlReady && type == TunnelFrames.STREAM_HELLO) {
                    onStreamHello(ctx.channel(), buf);
                    return;
                }
                if (!controlReady && type == TunnelFrames.HELLO) {
                    controlReady = true;
                    onHello(ctx.channel(), buf);
                    return;
                }
                Control control = ctx.channel().attr(CONTROL).get();
                if (control == null) {
                    ctx.close();
                    return;
                }
                switch (type) {
                    case TunnelFrames.PING -> send(ctx.channel(), TunnelFrames.PONG, null);
                    case TunnelFrames.PONG -> {
                        // Reader idle resets because this frame was read.
                    }
                    case TunnelFrames.WATCH -> onWatch(control, buf);
                    case TunnelFrames.CONNECT -> onConnect(control, buf);
                    case TunnelFrames.STATION_PASSWORD -> onStationPassword(control, buf);
                    case TunnelFrames.DISCONNECT -> onDisconnect(control, buf);
                    case TunnelFrames.OPEN_STREAM -> onOpenStream(control, buf);
                    case TunnelFrames.CLIPBOARD_FORMAT_LIST, TunnelFrames.CLIPBOARD_DATA_REQUEST,
                            TunnelFrames.CLIPBOARD_DATA_RESPONSE, TunnelFrames.CLIPBOARD_DATA_BEGIN,
                            TunnelFrames.CLIPBOARD_DATA_END -> forwardClipboard(control, type, buf);
                    default -> ctx.close();
                }
            } catch (RuntimeException ex) {
                log.debug("Tunnel frame was dropped: {}", ex.toString());
                ctx.close();
            } finally {
                buf.release();
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            controlClosed(ctx.channel());
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            QuietCloseHandlerAdapter.handle(ctx, cause);
        }
    }

    private static final class Control {
        private final String uuid;
        private final Channel channel;
        private final String admitted;
        private final Set<String> watch = new LinkedHashSet<>();
        private int role;
        private String peer;
        private volatile String password;

        private Control(String uuid, Channel channel, String admitted, String password) {
            this.uuid = uuid;
            this.channel = channel;
            this.admitted = admitted;
            this.password = password == null ? "" : password;
        }
    }

    private static final class Stream {
        private final long id;
        private final String visitorUuid;
        private final String agentUuid;
        private Channel visitor;
        private Channel agent;
        private boolean spliced;
        private ScheduledFuture<?> timeout;

        private Stream(long id, String visitorUuid, String agentUuid) {
            this.id = id;
            this.visitorUuid = visitorUuid;
            this.agentUuid = agentUuid;
        }
    }
}
