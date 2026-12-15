package io.github.connellite.proxy.tunnel.clipboard;

/** One clipboard format and its bytes. */
public record ClipboardItem(String mime, byte[] body) {

    public ClipboardItem {
        body = body == null ? new byte[0] : body;
    }

    public int size() {
        return body.length;
    }
}
