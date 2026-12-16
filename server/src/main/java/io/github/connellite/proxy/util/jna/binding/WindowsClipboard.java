package io.github.connellite.proxy.util.jna.binding;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.BaseTSD.SIZE_T;
import com.sun.jna.win32.StdCallLibrary;

/**
 * Loaded on first desktop access. JnaNativeConfiguration scans this package for library proxies.
 */
public interface WindowsClipboard extends StdCallLibrary {

    static WindowsClipboard instance() {
        return Loader.USER.instance();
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

    interface Kernel extends StdCallLibrary {
        static Kernel instance() {
            return Loader.KERNEL.instance();
        }

        Pointer GlobalAlloc(int flags, SIZE_T size);
        Pointer GlobalLock(Pointer handle);
        boolean GlobalUnlock(Pointer handle);
        SIZE_T GlobalSize(Pointer handle);
        Pointer GlobalFree(Pointer handle);
    }

    interface Shell extends StdCallLibrary {
        static Shell instance() {
            return Loader.SHELL.instance();
        }

        int DragQueryFileW(Pointer drop, int index, char[] path, int length);
    }

    /** Each DLL is loaded independently, only when its binding is requested. */
    final class Loader<T extends StdCallLibrary> {
        private static final Loader<WindowsClipboard> USER = new Loader<>("user32", WindowsClipboard.class);
        private static final Loader<Kernel> KERNEL = new Loader<>("kernel32", Kernel.class);
        private static final Loader<Shell> SHELL = new Loader<>("shell32", Shell.class);

        private final String name;
        private final Class<T> type;
        private volatile T instance;

        private Loader(String name, Class<T> type) {
            this.name = name;
            this.type = type;
        }

        private T instance() {
            T loaded = instance;
            if (loaded == null) {
                synchronized (this) {
                    loaded = instance;
                    if (loaded == null) {
                        loaded = Native.load(name, type);
                        instance = loaded;
                    }
                }
            }
            return loaded;
        }
    }
}
