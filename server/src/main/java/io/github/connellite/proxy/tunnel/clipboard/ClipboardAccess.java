package io.github.connellite.proxy.tunnel.clipboard;

import java.util.List;

/** Station clipboard. Implementations must tolerate a missing desktop. */
public interface ClipboardAccess {

    /** Return an empty list for an empty clipboard. Throw if temporarily unavailable. */
    List<ClipboardItem> snapshot();

    /** True only when the desktop accepted the new contents. */
    boolean write(String mime, byte[] body);
}
