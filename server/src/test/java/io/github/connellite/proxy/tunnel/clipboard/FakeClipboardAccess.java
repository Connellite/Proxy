package io.github.connellite.proxy.tunnel.clipboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory clipboard for bridge tests. {@link #write} replaces the whole clipboard. */
public final class FakeClipboardAccess implements ClipboardAccess {

    private final Map<String, byte[]> items = new LinkedHashMap<>();
    private int snapshots;

    public synchronized int snapshots() {
        return snapshots;
    }

    public synchronized void put(String mime, byte[] body) {
        if (body == null) {
            items.remove(mime);
        } else {
            items.put(mime, body);
        }
    }

    public synchronized byte[] get(String mime) {
        return items.get(mime);
    }

    @Override
    public synchronized List<ClipboardItem> snapshot() {
        snapshots++;
        List<ClipboardItem> list = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : items.entrySet()) {
            list.add(new ClipboardItem(entry.getKey(), entry.getValue()));
        }
        return list;
    }

    @Override
    public synchronized boolean write(String mime, byte[] body) {
        items.clear();
        if (mime != null && body != null) {
            items.put(mime, body);
        }
        return true;
    }
}
