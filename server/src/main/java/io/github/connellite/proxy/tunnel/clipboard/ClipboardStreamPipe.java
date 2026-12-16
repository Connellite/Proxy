package io.github.connellite.proxy.tunnel.clipboard;

import io.github.connellite.proxy.proxy.QuietCloseHandlerAdapter;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * After {@code STREAM_READY}, one side writes a fixed payload and the other reads that many bytes.
 */
public final class ClipboardStreamPipe {

    // A single large TLS write reports completion only after the entire file is flushed.
    private static final int WRITE_CHUNK = 16 * 1024;
    private final Runnable onProgress;
    private volatile Channel active;
    private final boolean writer;
    private final byte[] outgoing;
    private final int expected;
    private final Runnable onWritten;
    private final Consumer<byte[]> onRead;
    private final Consumer<Throwable> onFailed;
    private final AtomicBoolean finished = new AtomicBoolean();

    private ClipboardStreamPipe(boolean writer, byte[] outgoing, int expected, Runnable onProgress, Runnable onWritten,
                                Consumer<byte[]> onRead, Consumer<Throwable> onFailed) {
        this.writer = writer;
        this.outgoing = outgoing == null ? new byte[0] : outgoing;
        this.expected = expected;
        this.onProgress = onProgress;
        this.onWritten = onWritten;
        this.onRead = onRead;
        this.onFailed = onFailed;
    }

    public static ClipboardStreamPipe write(byte[] body, Runnable onProgress, Runnable onWritten, Consumer<Throwable> onFailed) {
        byte[] payload = body == null ? new byte[0] : body;
        return new ClipboardStreamPipe(true, payload, payload.length, onProgress, onWritten, null, onFailed);
    }

    public static ClipboardStreamPipe read(int expected, Runnable onProgress, Consumer<byte[]> onRead, Consumer<Throwable> onFailed) {
        if (!ClipboardFormats.withinHardCap(expected)) {
            ClipboardStreamPipe pipe = new ClipboardStreamPipe(false, null, 0, onProgress, null, onRead, onFailed);
            pipe.fail(new IOException("clipboard stream is too large"));
            return pipe;
        }
        return new ClipboardStreamPipe(false, null, expected, onProgress, null, onRead, onFailed);
    }

    public void fail(Throwable cause) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        Channel channel = active;
        if (channel != null) {
            channel.close();
        }
        if (onFailed != null) {
            onFailed.accept(cause == null ? new IOException("clipboard stream failed") : cause);
        }
    }

    /** Include connect and STREAM_READY in the transfer deadline. */
    public void attach(Channel channel) {
        active = channel;
        if (finished.get()) {
            channel.close();
        }
    }

    /** Takes ownership of any payload buffered after STREAM_READY. */
    public void start(Channel channel, ByteBuf prefix) {
        attach(channel);
        if (finished.get()) {
            if (prefix != null) {
                prefix.release();
            }
            channel.close();
            return;
        }
        onProgress.run(); // STREAM_READY starts a fresh idle interval.
        if (writer) {
            if (prefix != null) {
                prefix.release();
            }
            writeNext(channel, 0);
            return;
        }
        if (expected == 0) {
            if (prefix != null) {
                prefix.release();
            }
            finishRead(new byte[0]);
            channel.close();
            return;
        }
        ReadHandler handler = new ReadHandler();
        channel.pipeline().addLast("clipboard", handler);
        QuietCloseHandlerAdapter.installLast(channel.pipeline());
        channel.config().setAutoRead(false);
        if (prefix != null) {
            handler.absorb(prefix);
            prefix.release();
        }
        if (finished.get()) {
            channel.close();
        } else {
            channel.read();
        }
    }

    private void writeNext(Channel channel, int offset) {
        if (finished.get()) {
            return;
        }
        int length = Math.min(WRITE_CHUNK, expected - offset);
        int next = offset + length;
        channel.writeAndFlush(Unpooled.wrappedBuffer(outgoing, offset, length)).addListener(future -> {
            if (!future.isSuccess()) {
                fail(future.cause());
            } else if (next == expected) {
                finishWrite();
                channel.close();
            } else if (!finished.get()) {
                onProgress.run();
                channel.eventLoop().execute(() -> writeNext(channel, next));
            }
        });
    }

    private void finishWrite() {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        if (onWritten != null) {
            onWritten.run();
        }
    }

    private void finishRead(byte[] body) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        if (onRead != null) {
            onRead.accept(body);
        }
    }

    private final class ReadHandler extends ChannelInboundHandlerAdapter {
        private final byte[] buf = new byte[expected];
        private int filled;

        private void absorb(ByteBuf in) {
            int take = Math.min(in.readableBytes(), expected - filled);
            if (take > 0) {
                in.readBytes(buf, filled, take);
                filled += take;
                if (filled < expected) {
                    onProgress.run();
                }
            }
            if (filled == expected) {
                finishRead(buf);
            }
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ByteBuf in = (ByteBuf) msg;
            try {
                absorb(in);
                if (finished.get()) {
                    ctx.close();
                } else {
                    ctx.read();
                }
            } finally {
                in.release();
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            if (filled != expected) {
                fail(new IOException("clipboard stream closed early"));
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            fail(cause);
            ctx.close();
        }
    }
}
