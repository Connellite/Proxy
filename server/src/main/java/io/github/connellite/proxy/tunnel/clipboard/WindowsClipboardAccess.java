package io.github.connellite.proxy.tunnel.clipboard;

import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.BaseTSD.SIZE_T;
import io.github.connellite.proxy.util.jna.Win32Failure;
import io.github.connellite.proxy.util.jna.binding.WindowsClipboard;
import io.github.connellite.proxy.util.jna.binding.WindowsKernel;
import io.github.connellite.proxy.util.jna.binding.WindowsShell;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.github.connellite.proxy.tunnel.clipboard.ClipboardFormats.*;
import static java.nio.charset.StandardCharsets.UTF_16LE;
import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * One instance per bridge. Only the serial desktop worker calls these methods.
 */
final class WindowsClipboardAccess implements ClipboardAccess {

    private static final int CF_UNICODETEXT = 13;
    private static final int CF_HDROP = 15;
    private static final int CF_DIB = 8;
    private static final int GMEM_MOVEABLE = 2;
    private static final int DROPFILES_SIZE = 20;
    private final WindowsClipboard override;
    private int png;
    private int sequence;
    private List<ClipboardItem> cached = List.of();

    WindowsClipboardAccess(WindowsClipboard override) {
        this.override = override;
    }

    private WindowsClipboard user() {
        return override == null ? WindowsClipboard.instance() : override;
    }

    private int pngFormat() {
        if (png == 0) {
            png = user().RegisterClipboardFormatW(new WString("PNG"));
        }
        return png;
    }

    @Override
    public List<ClipboardItem> snapshot() {
        WindowsClipboard user = user();
        int current = user.GetClipboardSequenceNumber();
        if (current != 0 && current == sequence) {
            return cached;
        }
        if (!user.OpenClipboard(null)) {
            throw failure("OpenClipboard");
        }
        List<Path> paths = null;
        byte[] bytes = null;
        int format = 0;
        try {
            current = user.GetClipboardSequenceNumber();
            if (user.IsClipboardFormatAvailable(CF_HDROP)) {
                paths = filePaths(handle(CF_HDROP));
            } else {
                if (user.IsClipboardFormatAvailable(CF_UNICODETEXT)) {
                    format = CF_UNICODETEXT;
                } else if (pngFormat() != 0 && user.IsClipboardFormatAvailable(png)) {
                    format = png;
                } else if (user.IsClipboardFormatAvailable(CF_DIB)) {
                    format = CF_DIB;
                }
                if (format != 0) {
                    bytes = copy(handle(format), format == CF_UNICODETEXT ? 2L * HARD_MAX + 2 : HARD_MAX);
                }
            }
        } finally {
            user.CloseClipboard();
        }
        // Never hold the desktop clipboard open during file I/O or image conversion.
        String mime = PNG;
        if (paths != null) {
            mime = FILES;
            bytes = ClipboardFiles.encode(paths);
        } else if (bytes != null && format == CF_UNICODETEXT) {
            mime = TEXT;
            int end = 0;
            while (end + 1 < bytes.length && (bytes[end] != 0 || bytes[end + 1] != 0)) {
                end += 2;
            }
            bytes = new String(bytes, 0, end, UTF_16LE).getBytes(UTF_8);
        } else if (bytes != null && format == CF_DIB) {
            bytes = WindowsBitmap.toPng(bytes);
        } else if (bytes != null && format == png) {
            bytes = WindowsBitmap.pngPayload(bytes);
        }
        cached = bytes != null && bytes.length > 0 && withinHardCap(bytes.length)
                ? List.of(new ClipboardItem(mime, bytes)) : List.of();
        sequence = current;
        return cached;
    }

    private Pointer handle(int format) {
        Pointer handle = user().GetClipboardData(format);
        if (handle == null) {
            throw failure("GetClipboardData");
        }
        return handle;
    }

    private static byte[] copy(Pointer handle, long limit) {
        WindowsKernel kernel = WindowsKernel.instance();
        long size = kernel.GlobalSize(handle).longValue();
        if (size <= 0 || size > limit) {
            return null;
        }
        Pointer address = kernel.GlobalLock(handle);
        if (address == null) {
            throw failure("GlobalLock");
        }
        try {
            return address.getByteArray(0, (int) size);
        } finally {
            kernel.GlobalUnlock(handle);
        }
    }

    private static List<Path> filePaths(Pointer drop) {
        WindowsShell shell = WindowsShell.instance();
        int count = shell.DragQueryFileW(drop, -1, null, 0);
        if (count < 1 || count > 64) {
            return List.of();
        }
        List<Path> files = new ArrayList<>();
        char[] path = new char[32768];
        for (int i = 0; i < count; i++) {
            int length = shell.DragQueryFileW(drop, i, path, path.length);
            if (length > 0 && length < path.length) {
                files.add(Path.of(new String(path, 0, length)));
            }
        }
        return files;
    }

    private static byte[] dropFiles(List<File> files) {
        StringBuilder names = new StringBuilder();
        for (File file : files) {
            names.append(file.getAbsolutePath()).append('\0');
        }
        byte[] list = names.append('\0').toString().getBytes(UTF_16LE);
        return ByteBuffer.allocate(DROPFILES_SIZE + list.length).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(DROPFILES_SIZE).position(16).putInt(1).put(list).array();
    }

    @Override
    public boolean write(String mime, byte[] body) {
        if (body == null || !withinHardCap(body.length)) {
            return false;
        }
        int format;
        byte[] data;
        byte[] bitmap = null;
        if (TEXT.equals(mime)) {
            format = CF_UNICODETEXT;
            data = (new String(body, UTF_8) + '\0').getBytes(UTF_16LE);
        } else if (FILES.equals(mime)) {
            try {
                List<File> files = ClipboardFiles.materialize(body);
                if (files.isEmpty()) {
                    return false;
                }
                format = CF_HDROP;
                data = dropFiles(files);
            } catch (IOException ex) {
                return false;
            }
        } else if (PNG.equals(mime) && pngFormat() != 0 && WindowsBitmap.pngPayload(body) == body) {
            format = png;
            data = body;
            bitmap = WindowsBitmap.toDib(body);
        } else {
            return false;
        }

        // EmptyClipboard requires a real owner for subsequent SetClipboardData calls.
        WindowsClipboard user = user();
        Pointer window = user.CreateWindowExW(0, new WString("STATIC"), null, 0, 0, 0, 0, 0,
                Pointer.createConstant(-3L), null, null, null); // HWND_MESSAGE must be sign-extended on x64
        if (window == null) {
            throw failure("CreateWindowExW");
        }
        try {
            if (!user.OpenClipboard(window)) {
                throw failure("OpenClipboard");
            }
            try {
                publish(format, data, true);
                if (bitmap != null) {
                    publish(CF_DIB, bitmap, false);
                }
                sequence = 0;
                cached = List.of();
                return true;
            } finally {
                user.CloseClipboard();
            }
        } finally {
            user.DestroyWindow(window);
        }
    }

    private void publish(int format, byte[] data, boolean clear) {
        WindowsKernel kernel = WindowsKernel.instance();
        Pointer handle = kernel.GlobalAlloc(GMEM_MOVEABLE, new SIZE_T(data.length));
        if (handle == null) {
            throw failure("GlobalAlloc");
        }
        try {
            Pointer address = kernel.GlobalLock(handle);
            if (address == null) {
                throw failure("GlobalLock");
            }
            try {
                address.write(0, data, 0, data.length);
            } finally {
                kernel.GlobalUnlock(handle);
            }
            if (clear && !user().EmptyClipboard()) {
                throw failure("EmptyClipboard");
            }
            if (user().SetClipboardData(format, handle) == null) {
                throw failure("SetClipboardData");
            }
            handle = null; // Windows owns the memory after a successful transfer.
        } finally {
            if (handle != null) {
                kernel.GlobalFree(handle);
            }
        }
    }

    private static Win32Failure failure(String operation) {
        return new Win32Failure(operation);
    }
}
