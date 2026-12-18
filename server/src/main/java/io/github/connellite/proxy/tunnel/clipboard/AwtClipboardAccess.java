package io.github.connellite.proxy.tunnel.clipboard;

import org.jspecify.annotations.NonNull;

import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * System clipboard via AWT. A headless runtime reports an empty clipboard and ignores writes.
 */
public final class AwtClipboardAccess implements ClipboardAccess {

    // Allow a 5K desktop, but bound the uncompressed raster independently of PNG size.
    private static final int MAX_PIXELS = 16 * 1024 * 1024;
    private static final AwtClipboardAccess SHARED = new AwtClipboardAccess();

    private final Clipboard override;
    private volatile CachedPng cached;

    private record CachedPng(byte[] digest, WeakReference<byte[]> bytes) {
    }

    public AwtClipboardAccess() {
        this(null);
    }

    AwtClipboardAccess(Clipboard clipboard) {
        override = clipboard;
    }

    public static AwtClipboardAccess shared() {
        return SHARED;
    }

    @Override
    public List<ClipboardItem> snapshot() {
        Clipboard clipboard = clipboard();
        if (clipboard == null) {
            return List.of();
        }
        try {
            Transferable contents = clipboard.getContents(null);
            if (contents == null) {
                return List.of();
            }
            byte[] files = ClipboardFiles.fromTransferable(contents);
            if (files != null) {
                return List.of(new ClipboardItem(ClipboardFormats.FILES, files));
            }
            List<ClipboardItem> items = new ArrayList<>();
            if (contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                Object value = contents.getTransferData(DataFlavor.stringFlavor);
                if (value instanceof String text && !text.isEmpty()) {
                    byte[] bytes = textBytes(text);
                    if (bytes != null) {
                        items.add(new ClipboardItem(ClipboardFormats.TEXT, bytes));
                    }
                }
            }
            if (contents.isDataFlavorSupported(DataFlavor.imageFlavor)) {
                Object value = contents.getTransferData(DataFlavor.imageFlavor);
                byte[] png = pngBytes(value);
                if (png != null && png.length > 0) {
                    items.add(new ClipboardItem(ClipboardFormats.PNG, png));
                }
            }
            return List.copyOf(items);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not read the desktop clipboard", ex);
        }
    }

    @Override
    public boolean write(String mime, byte[] body) {
        Clipboard clipboard = clipboard();
        if (clipboard == null || mime == null || body == null || !ClipboardFormats.withinHardCap(body.length)) {
            return false;
        }
        try {
            switch (mime) {
                case ClipboardFormats.FILES -> {
                    List<File> files = ClipboardFiles.materialize(body);
                    if (!files.isEmpty()) {
                        FileSelection selection = new FileSelection(files);
                        clipboard.setContents(selection, selection);
                        return true;
                    }
                }
                case ClipboardFormats.TEXT -> {
                    clipboard.setContents(new StringSelection(new String(body, StandardCharsets.UTF_8)), null);
                    return true;
                }
                case ClipboardFormats.PNG -> {
                    BufferedImage image = readPng(body);
                    if (image != null) {
                        ImageSelection selection = new ImageSelection(image);
                        clipboard.setContents(selection, selection);
                        return true;
                    }
                }
            }
        } catch (Exception ex) {
            // The desktop clipboard can reject a flavor. Leave the previous contents in place.
        }
        return false;
    }

    private Clipboard clipboard() {
        if (override != null) {
            return override;
        }
        if (GraphicsEnvironment.isHeadless()) {
            return null;
        }
        return Toolkit.getDefaultToolkit().getSystemClipboard();
    }

    static boolean validSize(int width, int height) {
        return width > 0 && height > 0 && (long) width * height <= MAX_PIXELS;
    }

    static BufferedImage readPng(byte[] body) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(body))) {
            var readers = ImageIO.getImageReadersByFormatName("png");
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                return validSize(reader.getWidth(0), reader.getHeight(0)) ? reader.read(0) : null;
            } finally {
                reader.dispose();
            }
        }
    }

    private static byte[] textBytes(String text) throws IOException {
        if (text.length() > ClipboardFormats.HARD_MAX) {
            return null;
        }
        try {
            var out = new LimitedBuffer();
            try (var writer = new OutputStreamWriter(out, StandardCharsets.UTF_8)) {
                for (int offset = 0; offset < text.length(); offset += 8192) {
                    writer.write(text, offset, Math.min(8192, text.length() - offset));
                }
            }
            return out.toByteArray();
        } catch (TooLarge ignored) {
            return null;
        }
    }

    private static final class TooLarge extends RuntimeException {
    }

    private static final class LimitedBuffer extends ByteArrayOutputStream {
        @Override
        public void write(byte @NonNull [] bytes, int offset, int length) {
            if (length > ClipboardFormats.HARD_MAX - count) {
                throw new TooLarge();
            }
            super.write(bytes, offset, length);
        }

        @Override
        public void write(int value) {
            if (count >= ClipboardFormats.HARD_MAX) {
                throw new TooLarge();
            }
            super.write(value);
        }
    }

    // AWT can return a fresh Image for the same pixels on every poll.
    private static byte[] pixelDigest(BufferedImage image) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        int width = image.getWidth();
        int height = image.getHeight();
        digest.update(ByteBuffer.allocate(8).putInt(width).putInt(height).array());
        int[] pixels = new int[width];
        ByteBuffer row = ByteBuffer.allocate(width * Integer.BYTES);
        var ints = row.asIntBuffer();
        for (int y = 0; y < height; y++) {
            image.getRGB(0, y, width, 1, pixels, 0, width);
            ints.clear().put(pixels);
            digest.update(row.array());
        }
        return digest.digest();
    }

    byte[] pngBytes(Object value) throws Exception {
        if (!(value instanceof Image image) || !validSize(image.getWidth(null), image.getHeight(null))) {
            return null;
        }
        BufferedImage buffered = image instanceof BufferedImage ready ? ready : copy(image);
        if (buffered == null) {
            return null;
        }
        byte[] digest = pixelDigest(buffered);
        CachedPng previous = cached;
        if (previous != null && Arrays.equals(previous.digest(), digest)) {
            byte[] bytes = previous.bytes().get();
            if (bytes != null) {
                return bytes;
            }
        }
        var out = new LimitedBuffer();
        try {
            if (!ImageIO.write(buffered, "png", out)) {
                return null;
            }
            byte[] bytes = out.toByteArray();
            cached = new CachedPng(digest, new WeakReference<>(bytes));
            return bytes;
        } catch (TooLarge ignored) {
            return null;
        }
    }

    private static BufferedImage copy(Image image) {
        int width = image.getWidth(null);
        int height = image.getHeight(null);
        if (width <= 0 || height <= 0) {
            return null;
        }
        BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = buffered.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return buffered;
    }

    private record FileSelection(List<File> files) implements Transferable, ClipboardOwner {
        private static final DataFlavor URI_LIST = uriList();

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.javaFileListFlavor, URI_LIST};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.javaFileListFlavor.equals(flavor) || uriList(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (DataFlavor.javaFileListFlavor.equals(flavor)) {
                return files;
            }
            if (uriList(flavor)) {
                StringBuilder uris = new StringBuilder();
                for (File file : files) {
                    if (!uris.isEmpty()) {
                        uris.append("\r\n");
                    }
                    uris.append(file.toURI());
                }
                return uris.toString();
            }
            throw new UnsupportedFlavorException(flavor);
        }

        private static DataFlavor uriList() {
            try {
                return new DataFlavor("text/uri-list;class=java.lang.String");
            } catch (ClassNotFoundException ex) {
                throw new IllegalStateException(ex);
            }
        }

        private static boolean uriList(DataFlavor flavor) {
            return flavor != null && flavor.isMimeTypeEqual(URI_LIST);
        }

        @Override
        public void lostOwnership(Clipboard clipboard, Transferable contents) {
        }
    }

    private record ImageSelection(BufferedImage image) implements Transferable, ClipboardOwner {

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.imageFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.imageFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return image;
        }

        @Override
        public void lostOwnership(Clipboard clipboard, Transferable contents) {
        }
    }
}
