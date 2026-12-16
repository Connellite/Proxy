package io.github.connellite.proxy.tunnel.clipboard;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.Transferable;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static io.github.connellite.proxy.tunnel.TunnelFrames.*;
import static io.github.connellite.proxy.tunnel.clipboard.ClipboardFormats.*;
import static org.assertj.core.api.Assertions.assertThat;

class ClipboardSessionTest implements ClipboardSession.Wire {
    private final EmbeddedChannel clock = new EmbeddedChannel();
    private final FakeClipboardAccess access = new FakeClipboardAccess();
    private final List<Integer> requests = new ArrayList<>();
    private final List<Integer> offers = new ArrayList<>();
    private final List<Integer> responses = new ArrayList<>();
    private ClipboardSession session = new ClipboardSession(access, this, clock.eventLoop(), Runnable::run, true);
    private ClipboardStreamPipe pipe;

    ClipboardSessionTest() {
        session.start();
    }

    @AfterEach
    void close() {
        session.stop();
        clock.finishAndReleaseAll();
    }

    @Override
    public void send(int type, byte[] body) {
        var buf = Unpooled.wrappedBuffer(body);
        try {
            switch (type) {
                case CLIPBOARD_FORMAT_LIST -> offers.add(readClipboardFormatList(buf).seq());
                case CLIPBOARD_DATA_REQUEST -> requests.add(readClipboardDataRequest(buf).seq());
                case CLIPBOARD_DATA_RESPONSE -> responses.add(readClipboardDataResponse(buf).status());
            }
        } finally {
            buf.release();
        }
    }

    @Override
    public void transfer(ClipboardStreamPipe pipe) {
        this.pipe = pipe;
    }

    private void receive(int type, byte[] body) {
        var buf = Unpooled.wrappedBuffer(body);
        try {
            session.onFrame(type, buf);
        } finally {
            buf.release();
        }
    }

    private void announce(int seq) {
        receive(CLIPBOARD_FORMAT_LIST, clipboardFormatList(seq, List.of(new ClipboardFormat(TEXT, 1))));
    }

    private void reply(int seq, int value) {
        receive(CLIPBOARD_DATA_RESPONSE, clipboardDataResponse(seq, TEXT, CLIPBOARD_OK, new byte[]{(byte) value}));
    }

    private void local(byte... body) {
        access.put(TEXT, body);
        session.poll();
        session.poll();
    }

    private void expire() {
        advance(31);
    }

    private void advance(int seconds) {
        clock.advanceTimeBy(seconds, TimeUnit.SECONDS);
        clock.runScheduledPendingTasks();
    }

    @Test
    void activeReadCanTakeMoreThanThirtySeconds() {
        receive(CLIPBOARD_FORMAT_LIST, clipboardFormatList(1, List.of(new ClipboardFormat(TEXT, 3))));
        receive(CLIPBOARD_DATA_BEGIN, clipboardDataBegin(1, TEXT, 3));
        EmbeddedChannel data = new EmbeddedChannel();
        try {
            pipe.start(data, null);
            for (int i = 1; i <= 3; i++) {
                advance(20);
                assertThat(data.isOpen()).isTrue();
                data.writeInbound(Unpooled.wrappedBuffer(new byte[]{(byte) i}));
            }
            advance(20);
            receive(CLIPBOARD_DATA_END, clipboardDataEnd(1, CLIPBOARD_OK));
            assertThat(access.get(TEXT)).containsExactly(1, 2, 3);
        } finally {
            data.finishAndReleaseAll();
        }
    }

    @Test
    void completedWritesExtendTimeoutUntilProgressStops() {
        var slow = new ChannelOutboundHandlerAdapter() {
            ChannelPromise pending;

            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                ((ByteBuf) msg).release();
                pending = promise;
            }
        };
        EmbeddedChannel data = new EmbeddedChannel(slow);
        try {
            local(new byte[MAX_BODY]);
            receive(CLIPBOARD_DATA_REQUEST, clipboardDataRequest(1, TEXT));
            pipe.start(data, null);
            announce(2);
            for (int i = 0; i < 3; i++) {
                advance(20);
                assertThat(data.isOpen()).isTrue();
                slow.pending.setSuccess();
                data.runPendingTasks();
            }
            advance(29);
            assertThat(requests).isEmpty();
            advance(2);
            assertThat(data.isOpen()).isFalse();
            assertThat(requests).containsExactly(2);
        } finally {
            data.finishAndReleaseAll();
        }
    }

    @Test
    void remoteValueCanBeCopiedAgainAfterLocalChange() {
        announce(1);
        reply(1, 1);
        local((byte) 1);
        assertThat(offers).isEmpty();
        local((byte) 2);
        local((byte) 1);
        assertThat(offers).containsExactly(1, 2);
    }

    @Test
    void clearingRevokesOldOffer() {
        local((byte) 1);
        local();
        receive(CLIPBOARD_DATA_REQUEST, clipboardDataRequest(1, TEXT));
        assertThat(responses).containsExactly(CLIPBOARD_UNAVAILABLE);
    }

    @Test
    void onlyLatestChangeIsRequestedAfterTimeoutAndLateReplyIsIgnored() {
        announce(1);
        announce(2);
        announce(3);
        session.poll();
        assertThat(access.snapshots()).isZero();
        expire();
        assertThat(requests).containsExactly(1, 3);
        reply(3, 3);
        reply(1, 1);
        reply(3, 9);
        assertThat(access.get(TEXT)).containsExactly(3);
    }

    @Test
    void stalledStreamClosesAndMissingEndDoesNotBlockNextChange() {
        announce(1);
        receive(CLIPBOARD_DATA_BEGIN, clipboardDataBegin(1, TEXT, 1));
        EmbeddedChannel stalled = new EmbeddedChannel();
        pipe.start(stalled, null);
        expire();
        assertThat(stalled.isOpen()).isFalse();
        stalled.finishAndReleaseAll();
        announce(2);
        receive(CLIPBOARD_DATA_BEGIN, clipboardDataBegin(2, TEXT, 1));
        EmbeddedChannel complete = new EmbeddedChannel();
        pipe.start(complete, Unpooled.wrappedBuffer(new byte[]{2}));
        complete.finishAndReleaseAll();
        announce(3);
        expire();
        receive(CLIPBOARD_DATA_END, clipboardDataEnd(2, CLIPBOARD_OK));
        assertThat(access.get(TEXT)).isNull();
        assertThat(requests).containsExactly(1, 2, 3);
    }

    @Test
    void stalledSenderReleasesTheNextRequest() {
        local(new byte[MAX_BODY]);
        receive(CLIPBOARD_DATA_REQUEST, clipboardDataRequest(1, TEXT));
        assertThat(pipe).isNotNull();
        announce(2);
        assertThat(requests).isEmpty();
        expire();
        assertThat(requests).containsExactly(2);
    }

    @Test
    void endMayArriveBeforePayload() {
        announce(1);
        receive(CLIPBOARD_DATA_BEGIN, clipboardDataBegin(1, TEXT, 1));
        receive(CLIPBOARD_DATA_END, clipboardDataEnd(1, CLIPBOARD_OK));
        assertThat(access.get(TEXT)).isNull();
        EmbeddedChannel data = new EmbeddedChannel();
        pipe.start(data, Unpooled.wrappedBuffer(new byte[]{4}));
        data.finishAndReleaseAll();
        assertThat(access.get(TEXT)).containsExactly(4);
    }

    @Test
    void retriesBusyDesktopAndDoesNotEchoPreviousContentsAfterFailedWrite() {
        var desktop = new Clipboard("busy") {
            int attempts;
            @Override
            public synchronized void setContents(Transferable contents, ClipboardOwner owner) {
                if (++attempts != 2) {
                    throw new IllegalStateException("busy");
                }
                super.setContents(contents, owner);
            }
        };
        session.stop();
        session = new ClipboardSession(new AwtClipboardAccess(desktop), this, clock.eventLoop(), Runnable::run, true);
        session.start();
        announce(1);
        reply(1, 'a');
        assertThat(desktop.attempts).isEqualTo(2);
        announce(2);
        reply(2, 'b');
        assertThat(desktop.attempts).isEqualTo(5);
        session.poll();
        session.poll();
        assertThat(offers).isEmpty();
    }

    @Test
    void agentYieldsWhenOffersCross() {
        session.stop();
        session = new ClipboardSession(access, this, clock.eventLoop(), Runnable::run, false);
        session.start();
        local((byte) 1);
        announce(1);
        receive(CLIPBOARD_DATA_REQUEST, clipboardDataRequest(1, TEXT));
        assertThat(responses).containsExactly(CLIPBOARD_UNAVAILABLE);
        reply(1, 2);
        assertThat(access.get(TEXT)).containsExactly(2);
    }

    @Test
    void desktopAcceptsRealPngAndRejectsBrokenImageWithoutReplacingIt() throws Exception {
        var desktop = new AwtClipboardAccess(new Clipboard("test"));
        var image = new BufferedImage(4, 3, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(1, 1, 0xff123456);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        assertThat(desktop.write(PNG, bytes.toByteArray())).isTrue();
        assertThat(desktop.write(PNG, new byte[]{1, 2, 3})).isFalse();
        assertThat(desktop.snapshot().get(0).body()).isEqualTo(bytes.toByteArray());
    }
}
