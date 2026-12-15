package io.github.connellite.proxy.tunnel.clipboard;

import io.github.connellite.proxy.tunnel.TunnelFrames;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Clipboard mime types, size limits, and the internal stream target. */
public final class ClipboardFormats {

    public static final String TEXT = "text/plain";
    public static final String PNG = "image/png";

    /** Protocol-only target. Not a forward row and not a dial address. */
    public static final String HOST = "clipboard";
    public static final int PORT = 0;

    public static final int HARD_MAX = 32 * 1024 * 1024;

    private ClipboardFormats() {
    }

    public static boolean isMagic(String host, int port) {
        return HOST.equals(host) && port == PORT;
    }

    public static boolean withinHardCap(int size) {
        return size >= 0 && size <= HARD_MAX;
    }

    /** Overhead of {@code CLIPBOARD_DATA_RESPONSE} before the body, so the frame stays within {@link TunnelFrames#MAX_BODY}. */
    public static boolean fitsInline(String mime, int size) {
        if (size < 0) {
            return false;
        }
        int mimeBytes = mime == null ? 0 : mime.getBytes(StandardCharsets.UTF_8).length;
        // Netty limits the entire frame, including length and type.
        long overhead = 4L + 1L + 4L + 2L + mimeBytes + 1L;
        return overhead + size <= TunnelFrames.MAX_BODY;
    }

    static TunnelFrames.ClipboardFormat prefer(List<TunnelFrames.ClipboardFormat> formats) {
        TunnelFrames.ClipboardFormat png = null;
        for (var format : formats) {
            if (format.size() == 0 || !withinHardCap(format.size())) {
                continue;
            }
            if (TEXT.equals(format.mime())) {
                return format;
            }
            if (PNG.equals(format.mime())) {
                png = format;
            }
        }
        return png;
    }
}
