package io.github.connellite.proxy.tunnel.clipboard;

import io.github.connellite.proxy.util.RuntimeEnvironment;

import java.util.List;

/** Station clipboard. Implementations must tolerate a missing desktop. */
public interface ClipboardAccess {

    static ClipboardAccess system() {
        return RuntimeEnvironment.isNativeImage() && RuntimeEnvironment.isWindows()
                ? new WindowsClipboardAccess(null) : AwtClipboardAccess.shared();
    }

    /** Return an empty list for an empty clipboard. Throw if temporarily unavailable. */
    List<ClipboardItem> snapshot();

    /** True only when the desktop accepted the new contents. */
    boolean write(String mime, byte[] body);
}
