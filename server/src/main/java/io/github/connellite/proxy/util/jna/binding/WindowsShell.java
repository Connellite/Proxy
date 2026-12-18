package io.github.connellite.proxy.util.jna.binding;

import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

/** shell32 subset loaded on the first call to {@link #instance()}. */
public interface WindowsShell extends StdCallLibrary {

    LibraryLoader<WindowsShell> SHELL = new LibraryLoader<>("shell32", WindowsShell.class);

    static WindowsShell instance() {
        return SHELL.instance();
    }

    int DragQueryFileW(Pointer drop, int index, char[] path, int length);
}
