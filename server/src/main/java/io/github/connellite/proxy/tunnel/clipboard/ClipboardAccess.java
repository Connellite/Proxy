package io.github.connellite.proxy.tunnel.clipboard;

import java.util.List;

/** Station clipboard. Implementations must tolerate a missing desktop. */
public interface ClipboardAccess {

    List<ClipboardItem> snapshot();

    void write(String mime, byte[] body);
}
