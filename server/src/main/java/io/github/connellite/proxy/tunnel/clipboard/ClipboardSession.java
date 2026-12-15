package io.github.connellite.proxy.tunnel.clipboard;

import io.github.connellite.proxy.tunnel.TunnelFrames;
import io.netty.buffer.ByteBuf;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Offer, request, and apply clipboard bytes for one bridge.
 * A payload that fits in a control frame is inline. A larger one uses {@link ClipboardStreamPipe}.
 */
public final class ClipboardSession {

    private final Object lock = new Object();
    private final ClipboardAccess access;
    private final Wire wire;

    private boolean running;
    private String offeredFp = "";
    private String pendingFp = "";
    private List<ClipboardItem> pendingItems = List.of();
    private int offeredSeq;
    private Map<String, byte[]> offeredBodies = Map.of();
    private boolean offered;
    private String suppressFp = "";

    private int remoteSeq = -1;
    private String requestedMime = "";
    private boolean waiting;
    private boolean settled;
    private boolean streaming;
    private byte[] streamBody;
    private boolean streamEnd;
    private int streamStatus = -1;

    public ClipboardSession(ClipboardAccess access, Wire wire) {
        this.access = access;
        this.wire = wire;
    }

    public void start() {
        synchronized (lock) {
            running = true;
        }
        poll();
    }

    public void stop() {
        synchronized (lock) {
            running = false;
            waiting = false;
            streaming = false;
        }
    }

    public boolean offered() {
        synchronized (lock) {
            return offered;
        }
    }

    public boolean settled() {
        synchronized (lock) {
            return settled;
        }
    }

    /** Debounced local change. The first differing sample is held; the next equal sample is offered. */
    public void poll() {
        List<ClipboardItem> raw;
        try {
            raw = access.snapshot();
        } catch (RuntimeException ex) {
            return;
        }
        List<ClipboardItem> items = supported(raw);
        String fp = fingerprint(items);
        int seq = 0;
        boolean send = false;
        synchronized (lock) {
            if (!running || waiting || streaming) {
                return;
            }
            if (!suppressFp.isEmpty() && suppressFp.equals(fp)) {
                offeredFp = fp;
                pendingFp = fp;
                return;
            }
            if (fp.equals(offeredFp)) {
                pendingFp = fp;
                return;
            }
            if (items.isEmpty()) {
                pendingFp = fp;
                offeredFp = fp;
                return;
            }
            if (!fp.equals(pendingFp)) {
                pendingFp = fp;
                pendingItems = items;
                return;
            }
            items = pendingItems;
            offeredFp = fp;
            offeredSeq++;
            if (offeredSeq == 0) {
                offeredSeq = 1;
            }
            seq = offeredSeq;
            Map<String, byte[]> bodies = new LinkedHashMap<>();
            for (ClipboardItem item : items) {
                bodies.put(item.mime(), item.body());
            }
            offeredBodies = bodies;
            offered = true;
            send = true;
        }
        if (send) {
            wire.send(TunnelFrames.CLIPBOARD_FORMAT_LIST, TunnelFrames.clipboardFormatList(seq, formats(items)));
        }
    }

    public void onFrame(int type, ByteBuf buf) {
        switch (type) {
            case TunnelFrames.CLIPBOARD_FORMAT_LIST -> onFormatList(buf);
            case TunnelFrames.CLIPBOARD_DATA_REQUEST -> onDataRequest(buf);
            case TunnelFrames.CLIPBOARD_DATA_RESPONSE -> onDataResponse(buf);
            case TunnelFrames.CLIPBOARD_DATA_BEGIN -> onDataBegin(buf);
            case TunnelFrames.CLIPBOARD_DATA_END -> onDataEnd(buf);
            default -> {
            }
        }
    }

    private void onFormatList(ByteBuf buf) {
        TunnelFrames.ClipboardFormatList list = TunnelFrames.readClipboardFormatList(buf);
        String mime = choose(list);
        if (mime == null) {
            return;
        }
        synchronized (lock) {
            if (!running || waiting || streaming) {
                return;
            }
            remoteSeq = list.seq();
            requestedMime = mime;
            streamBody = null;
            streamEnd = false;
            streamStatus = -1;
            settled = false;
            waiting = true;
        }
        wire.send(TunnelFrames.CLIPBOARD_DATA_REQUEST, TunnelFrames.clipboardDataRequest(list.seq(), mime));
    }

    private void onDataRequest(ByteBuf buf) {
        TunnelFrames.ClipboardDataRequest request = TunnelFrames.readClipboardDataRequest(buf);
        byte[] body;
        synchronized (lock) {
            if (!running) {
                return;
            }
            body = request.seq() == offeredSeq ? offeredBodies.get(request.mime()) : null;
        }
        if (body == null) {
            respond(request.seq(), request.mime(), TunnelFrames.CLIPBOARD_UNAVAILABLE, null);
            return;
        }
        if (!ClipboardFormats.withinHardCap(body.length)) {
            respond(request.seq(), request.mime(), TunnelFrames.CLIPBOARD_TOO_LARGE, null);
            return;
        }
        if (ClipboardFormats.fitsInline(request.mime(), body.length)) {
            respond(request.seq(), request.mime(), TunnelFrames.CLIPBOARD_OK, body);
            return;
        }
        synchronized (lock) {
            streaming = true;
        }
        byte[] payload = body;
        // Park the pipe before BEGIN so a fast OPEN_STREAM cannot arrive first.
        wire.transfer(ClipboardStreamPipe.write(payload, () -> finishWrite(request.seq(), TunnelFrames.CLIPBOARD_OK),
                error -> finishWrite(request.seq(), TunnelFrames.CLIPBOARD_UNAVAILABLE)));
        wire.send(TunnelFrames.CLIPBOARD_DATA_BEGIN,
                TunnelFrames.clipboardDataBegin(request.seq(), request.mime(), body.length));
    }

    private void finishWrite(int seq, int status) {
        synchronized (lock) {
            streaming = false;
        }
        wire.send(TunnelFrames.CLIPBOARD_DATA_END, TunnelFrames.clipboardDataEnd(seq, status));
    }

    private void onDataResponse(ByteBuf buf) {
        TunnelFrames.ClipboardDataResponse response = TunnelFrames.readClipboardDataResponse(buf);
        boolean apply = false;
        synchronized (lock) {
            if (!running || response.seq() != remoteSeq || !requestedMime.equals(response.mime())) {
                return;
            }
            waiting = false;
            if (response.status() != TunnelFrames.CLIPBOARD_OK) {
                settled = true;
                return;
            }
            apply = true;
        }
        if (apply) {
            apply(response.mime(), response.body());
        }
    }

    private void onDataBegin(ByteBuf buf) {
        TunnelFrames.ClipboardDataBegin begin = TunnelFrames.readClipboardDataBegin(buf);
        synchronized (lock) {
            if (!running || begin.seq() != remoteSeq || !requestedMime.equals(begin.mime())) {
                return;
            }
            if (!ClipboardFormats.withinHardCap(begin.size())) {
                waiting = false;
                settled = true;
                return;
            }
            streamBody = null;
            streamEnd = false;
            streamStatus = -1;
            streaming = true;
        }
        wire.transfer(ClipboardStreamPipe.read(begin.size(),
                bytes -> onStreamBytes(begin.seq(), begin.mime(), bytes),
                error -> onStreamFailed(begin.seq())));
    }

    private void onDataEnd(ByteBuf buf) {
        TunnelFrames.ClipboardDataEnd end = TunnelFrames.readClipboardDataEnd(buf);
        byte[] ready = null;
        String mime = null;
        synchronized (lock) {
            if (!running || end.seq() != remoteSeq) {
                return;
            }
            streamEnd = true;
            streamStatus = end.status();
            if (streamBody == null) {
                return;
            }
            ready = takeStreamLocked();
            mime = requestedMime;
        }
        if (ready != null) {
            apply(mime, ready);
        }
    }

    private void onStreamBytes(int seq, String mime, byte[] bytes) {
        byte[] ready = null;
        synchronized (lock) {
            if (!running || seq != remoteSeq || !mime.equals(requestedMime)) {
                return;
            }
            streamBody = bytes;
            if (!streamEnd) {
                return;
            }
            ready = takeStreamLocked();
        }
        if (ready != null) {
            apply(mime, ready);
        }
    }

    private void onStreamFailed(int seq) {
        synchronized (lock) {
            if (seq != remoteSeq) {
                return;
            }
            streaming = false;
            waiting = false;
            settled = true;
            streamBody = null;
        }
    }

    /** Returns the body when the stream ended successfully, or null when the transfer is finished without apply. */
    private byte[] takeStreamLocked() {
        streaming = false;
        waiting = false;
        settled = true;
        byte[] body = streamBody;
        streamBody = null;
        if (streamStatus != TunnelFrames.CLIPBOARD_OK || body == null) {
            return null;
        }
        return body;
    }

    private void apply(String mime, byte[] body) {
        try {
            access.write(mime, body);
        } catch (RuntimeException ex) {
            synchronized (lock) {
                waiting = false;
                streaming = false;
                settled = true;
            }
            return;
        }
        String fp = fingerprint(List.of(new ClipboardItem(mime, body)));
        synchronized (lock) {
            suppressFp = fp;
            offeredFp = fp;
            pendingFp = fp;
            waiting = false;
            streaming = false;
            settled = true;
        }
    }

    private void respond(int seq, String mime, int status, byte[] body) {
        wire.send(TunnelFrames.CLIPBOARD_DATA_RESPONSE, TunnelFrames.clipboardDataResponse(seq, mime, status, body));
    }

    private static String choose(TunnelFrames.ClipboardFormatList list) {
        List<String> mimes = new ArrayList<>();
        for (TunnelFrames.ClipboardFormat format : list.formats()) {
            if (ClipboardFormats.TEXT.equals(format.mime()) || ClipboardFormats.PNG.equals(format.mime())) {
                mimes.add(format.mime());
            }
        }
        return ClipboardFormats.prefer(mimes);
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
        ClipboardItem text = null;
        ClipboardItem png = null;
        for (ClipboardItem item : raw) {
            if (item == null || item.body().length == 0) {
                continue;
            }
            if (text == null && ClipboardFormats.TEXT.equals(item.mime())) {
                text = item;
            } else if (png == null && ClipboardFormats.PNG.equals(item.mime())) {
                png = item;
            }
        }
        List<ClipboardItem> items = new ArrayList<>();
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
