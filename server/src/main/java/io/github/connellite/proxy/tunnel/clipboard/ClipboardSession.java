package io.github.connellite.proxy.tunnel.clipboard;

import io.github.connellite.proxy.tunnel.TunnelFrames;
import io.github.connellite.proxy.util.jna.Win32Failure;
import io.netty.buffer.ByteBuf;
import lombok.extern.slf4j.Slf4j;

import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Offer, request, and apply clipboard bytes for one bridge.
 * A payload that fits in a control frame is inline. A larger one uses {@link ClipboardStreamPipe}.
 */
@Slf4j
public final class ClipboardSession {

    private static final int TIMEOUT_SECONDS = 30;
    private final ClipboardAccess access;
    private final Wire wire;
    private final ScheduledExecutorService timer;
    private final Executor worker;
    private final boolean visitor;

    private volatile boolean running;
    private String offeredFp = "";
    private String pendingFp = "";
    private int offeredSeq;
    private Map<String, byte[]> offeredBodies = Map.of();
    private Send outgoing;
    private volatile Receive incoming;
    private TunnelFrames.ClipboardFormatList queued;
    private boolean settled;
    private boolean readFailureLogged;

    private static final class Send {
        final int seq;
        ClipboardStreamPipe pipe;
        ScheduledFuture<?> deadline;

        Send(int seq) {
            this.seq = seq;
        }
    }

    private static final class Receive {
        final int seq;
        final String mime;
        final int size;
        ScheduledFuture<?> deadline;
        ClipboardStreamPipe pipe;
        byte[] body;
        boolean ended;
        boolean applying;

        Receive(int seq, TunnelFrames.ClipboardFormat format) {
            this.seq = seq;
            mime = format.mime();
            size = format.size();
        }
    }

    public ClipboardSession(ClipboardAccess access, Wire wire, ScheduledExecutorService timer,
                            Executor worker, boolean visitor) {
        this.access = access;
        this.wire = wire;
        this.timer = timer;
        this.worker = worker;
        this.visitor = visitor;
    }

    public synchronized void start() {
        running = true;
    }

    public synchronized void stop() {
        running = false;
        queued = null;
        offeredBodies = Map.of();
        if (incoming != null) {
            finishReceive(incoming);
        }
        if (outgoing != null) {
            outgoing.pipe.fail(new IOException("clipboard stopped"));
        }
    }

    public synchronized boolean offered() {
        return !offeredBodies.isEmpty();
    }

    public synchronized boolean settled() {
        return settled;
    }

    private boolean busy() {
        return !running || incoming != null || outgoing != null;
    }

    /** Called only by the desktop worker. Discard samples overtaken by a remote write. */
    public void poll() {
        synchronized (this) {
            if (busy()) {
                return;
            }
        }
        List<ClipboardItem> items;
        String fp;
        try {
            items = supported(access.snapshot());
            fp = fingerprint(items);
            readFailureLogged = false;
        } catch (RuntimeException | LinkageError | AWTError unavailable) {
            if (!readFailureLogged) {
                String reason = failureReason(unavailable);
                log.warn("Clipboard read failed using {} ({}), polling will continue", access.getClass().getSimpleName(), reason);
                readFailureLogged = true;
            }
            return;
        }
        synchronized (this) {
            if (busy()) {
                return;
            }
            if (items.isEmpty()) {
                offeredBodies = Map.of();
                pendingFp = offeredFp = fp;
                return;
            }
            if (fp.equals(offeredFp) || !fp.equals(pendingFp)) {
                pendingFp = fp;
                return;
            }
            offeredFp = fp;
            if (++offeredSeq == 0) {
                offeredSeq++;
            }
            Map<String, byte[]> bodies = new LinkedHashMap<>();
            for (ClipboardItem item : items) {
                bodies.put(item.mime(), item.body());
            }
            offeredBodies = bodies;
            wire.send(TunnelFrames.CLIPBOARD_FORMAT_LIST, TunnelFrames.clipboardFormatList(offeredSeq, formats(items)));
        }
    }

    public synchronized void onFrame(int type, ByteBuf buf) {
        if (!running) {
            return;
        }
        switch (type) {
            case TunnelFrames.CLIPBOARD_FORMAT_LIST -> {
                queued = TunnelFrames.readClipboardFormatList(buf);
                requestNext();
            }
            case TunnelFrames.CLIPBOARD_DATA_REQUEST -> onDataRequest(buf);
            case TunnelFrames.CLIPBOARD_DATA_RESPONSE -> onDataResponse(buf);
            case TunnelFrames.CLIPBOARD_DATA_BEGIN -> onDataBegin(buf);
            case TunnelFrames.CLIPBOARD_DATA_END -> onDataEnd(buf);
            default -> { }
        }
    }

    private void requestNext() {
        if (busy() || queued == null) {
            return;
        }
        TunnelFrames.ClipboardFormatList list = queued;
        queued = null;
        var format = ClipboardFormats.prefer(list.formats());
        if (format == null) {
            settled = true;
            return;
        }
        Receive rx = new Receive(list.seq(), format);
        incoming = rx;
        settled = false;
        armDeadline(rx);
        wire.send(TunnelFrames.CLIPBOARD_DATA_REQUEST, TunnelFrames.clipboardDataRequest(rx.seq, rx.mime));
    }

    private synchronized void armDeadline(Receive rx) {
        if (incoming != rx || rx.applying) {
            return;
        }
        if (rx.deadline != null) {
            rx.deadline.cancel(false);
        }
        rx.deadline = timer.schedule(() -> finishReceive(rx), TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private synchronized void armDeadline(Send tx) {
        if (outgoing != tx) {
            return;
        }
        if (tx.deadline != null) {
            tx.deadline.cancel(false);
        }
        tx.deadline = timer.schedule(() -> tx.pipe.fail(new IOException("clipboard send idle timeout")),
                TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private void onDataRequest(ByteBuf buf) {
        var request = TunnelFrames.readClipboardDataRequest(buf);
        byte[] body = request.seq() == offeredSeq ? offeredBodies.get(request.mime()) : null;
        // Crossed offers: only the visitor serves its offer. Never pair two pipes on one agent.
        boolean yieldToPeer = incoming != null && (!visitor || incoming.pipe != null || incoming.applying);
        if (body == null || outgoing != null || yieldToPeer) {
            respond(request.seq(), request.mime(), TunnelFrames.CLIPBOARD_UNAVAILABLE, null);
            return;
        }
        if (ClipboardFormats.fitsInline(request.mime(), body.length)) {
            respond(request.seq(), request.mime(), TunnelFrames.CLIPBOARD_OK, body);
            return;
        }
        Send tx = new Send(request.seq());
        outgoing = tx;
        tx.pipe = ClipboardStreamPipe.write(body, () -> armDeadline(tx),
                () -> finishWrite(tx, TunnelFrames.CLIPBOARD_OK),
                error -> finishWrite(tx, TunnelFrames.CLIPBOARD_UNAVAILABLE));
        armDeadline(tx);
        // Control frames are ordered. The agent must see BEGIN before the visitor's OPEN_STREAM.
        wire.send(TunnelFrames.CLIPBOARD_DATA_BEGIN,
                TunnelFrames.clipboardDataBegin(tx.seq, request.mime(), body.length));
        wire.transfer(tx.pipe);
    }

    private synchronized void finishWrite(Send tx, int status) {
        if (outgoing != tx) {
            return;
        }
        outgoing = null;
        tx.deadline.cancel(false);
        if (running) {
            wire.send(TunnelFrames.CLIPBOARD_DATA_END, TunnelFrames.clipboardDataEnd(tx.seq, status));
            requestNext();
        }
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    boolean expecting(Receive rx, int seq, String mime) {
        return rx != null && !rx.applying && rx.pipe == null && rx.seq == seq && rx.mime.equals(mime);
    }

    private void onDataResponse(ByteBuf buf) {
        var response = TunnelFrames.readClipboardDataResponse(buf);
        Receive rx = incoming;
        if (!expecting(rx, response.seq(), response.mime())) {
            return;
        }
        if (response.status() != TunnelFrames.CLIPBOARD_OK || response.body().length != rx.size) {
            finishReceive(rx);
            return;
        }
        apply(rx, response.body());
    }

    private void onDataBegin(ByteBuf buf) {
        var begin = TunnelFrames.readClipboardDataBegin(buf);
        Receive rx = incoming;
        if (!expecting(rx, begin.seq(), begin.mime())) {
            return;
        }
        if (begin.size() != rx.size || outgoing != null) {
            finishReceive(rx);
            return;
        }
        armDeadline(rx);
        rx.pipe = ClipboardStreamPipe.read(rx.size, () -> armDeadline(rx),
                bytes -> onStreamBytes(rx, bytes), error -> finishReceive(rx));
        wire.transfer(rx.pipe);
    }

    private void onDataEnd(ByteBuf buf) {
        var end = TunnelFrames.readClipboardDataEnd(buf);
        Receive rx = incoming;
        if (rx == null || rx.seq != end.seq() || rx.pipe == null || rx.applying) {
            return;
        }
        if (end.status() != TunnelFrames.CLIPBOARD_OK) {
            finishReceive(rx);
        } else {
            rx.ended = true;
            if (rx.body != null) {
                apply(rx, rx.body);
            }
        }
    }

    private synchronized void onStreamBytes(Receive rx, byte[] bytes) {
        if (rx != incoming || rx.applying) {
            return;
        }
        if (rx.ended) {
            apply(rx, bytes);
        } else {
            rx.body = bytes;
            armDeadline(rx);
        }
    }

    private void apply(Receive rx, byte[] body) {
        rx.applying = true;
        rx.deadline.cancel(false);
        worker.execute(() -> {
            try {
                for (int attempt = 0; attempt < 3 && running && incoming == rx; attempt++) {
                    if (tryWrite(rx.mime, body, attempt == 2)) {
                        String fp = fingerprint(List.of(new ClipboardItem(rx.mime, body)));
                        synchronized (this) {
                            if (incoming == rx) {
                                pendingFp = offeredFp = fp;
                                offeredBodies = Map.of();
                            }
                        }
                        return;
                    }
                    if (attempt < 2) {
                        Thread.sleep(50);
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                finishReceive(rx);
            }
        });
    }

    private boolean tryWrite(String mime, byte[] body, boolean lastAttempt) {
        try {
            boolean written = access.write(mime, body);
            if (!written && lastAttempt) {
                log.warn("Clipboard write rejected by {}", access.getClass().getSimpleName());
            }
            return written;
        } catch (RuntimeException | LinkageError | AWTError failure) {
            if (lastAttempt) {
                String reason = failureReason(failure);
                log.warn("Clipboard write failed using {} ({})", access.getClass().getSimpleName(), reason);
            }
            return false;
        }
    }

    private static String failureReason(Throwable error) {
        return error instanceof Win32Failure ? error.getMessage() : error.getClass().getName();
    }

    private synchronized void finishReceive(Receive rx) {
        if (incoming != rx) {
            return;
        }
        incoming = null;
        rx.deadline.cancel(false);
        if (rx.pipe != null) {
            rx.pipe.fail(new IOException("clipboard receive cancelled"));
        }
        settled = true;
        requestNext();
    }

    private void respond(int seq, String mime, int status, byte[] body) {
        wire.send(TunnelFrames.CLIPBOARD_DATA_RESPONSE, TunnelFrames.clipboardDataResponse(seq, mime, status, body));
    }

    private static List<TunnelFrames.ClipboardFormat> formats(List<ClipboardItem> items) {
        List<TunnelFrames.ClipboardFormat> formats = new ArrayList<>();
        for (ClipboardItem item : items) {
            formats.add(new TunnelFrames.ClipboardFormat(item.mime(), item.size()));
        }
        return formats;
    }

    private static List<ClipboardItem> supported(List<ClipboardItem> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        ClipboardItem files = null;
        ClipboardItem text = null;
        ClipboardItem png = null;
        for (ClipboardItem item : raw) {
            if (item == null || item.size() == 0 || !ClipboardFormats.withinHardCap(item.size())) {
                continue;
            }
            if (files == null && ClipboardFormats.FILES.equals(item.mime())) {
                files = item;
            } else if (text == null && ClipboardFormats.TEXT.equals(item.mime())) {
                text = item;
            } else if (png == null && ClipboardFormats.PNG.equals(item.mime())) {
                png = item;
            }
        }
        List<ClipboardItem> items = new ArrayList<>();
        if (files != null) {
            items.add(files);
        }
        if (text != null) {
            items.add(text);
        }
        if (png != null) {
            items.add(png);
        }
        return items;
    }

    private static String fingerprint(List<ClipboardItem> items) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (ClipboardItem item : items) {
                digest.update(item.mime().getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(item.body());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Sends control frames and attaches the clipboard data pipe. The visitor opens the stream. */
    public interface Wire {
        void send(int type, byte[] body);

        void transfer(ClipboardStreamPipe pipe);
    }
}
