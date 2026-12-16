package io.github.connellite.proxy.util.jna.binding;

import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;

/**
 * Loaded on first desktop access. JnaNativeConfiguration scans this package for library proxies.
 */
public interface WindowsClipboard extends StdCallLibrary {

    LibraryLoader<WindowsClipboard> USER = new LibraryLoader<>("user32", WindowsClipboard.class);

    static WindowsClipboard instance() {
        return USER.instance();
    }

    int GetClipboardSequenceNumber();
    int RegisterClipboardFormatW(WString name);
    boolean OpenClipboard(Pointer owner);
    boolean CloseClipboard();
    boolean EmptyClipboard();
    boolean IsClipboardFormatAvailable(int format);
    Pointer GetClipboardData(int format);
    Pointer SetClipboardData(int format, Pointer handle);
    Pointer CreateWindowExW(int exStyle, WString type, WString name, int style, int x, int y,
                            int width, int height, Pointer parent, Pointer menu, Pointer instance, Pointer param);
    boolean DestroyWindow(Pointer window);
}
