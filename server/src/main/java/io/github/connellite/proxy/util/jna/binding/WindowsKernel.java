package io.github.connellite.proxy.util.jna.binding;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.BaseTSD.SIZE_T;
import com.sun.jna.win32.StdCallLibrary;

/** kernel32 subset loaded on the first call to {@link #instance()}. */
public interface WindowsKernel extends StdCallLibrary {

    LibraryLoader<WindowsKernel> KERNEL = new LibraryLoader<>("kernel32", WindowsKernel.class);

    static WindowsKernel instance() {
        return KERNEL.instance();
    }

    Pointer GlobalAlloc(int flags, SIZE_T size);
    Pointer GlobalLock(Pointer handle);
    boolean GlobalUnlock(Pointer handle);
    SIZE_T GlobalSize(Pointer handle);
    Pointer GlobalFree(Pointer handle);
}
