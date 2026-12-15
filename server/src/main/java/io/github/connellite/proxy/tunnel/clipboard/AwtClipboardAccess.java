package io.github.connellite.proxy.tunnel.clipboard;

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
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * System clipboard via AWT. A headless runtime reports an empty clipboard and ignores writes.
 */
public final class AwtClipboardAccess implements ClipboardAccess {

    private static final AwtClipboardAccess SHARED = new AwtClipboardAccess();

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
            List<ClipboardItem> items = new ArrayList<>();
            if (contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                Object value = contents.getTransferData(DataFlavor.stringFlavor);
                if (value instanceof String text && !text.isEmpty()) {
                    items.add(new ClipboardItem(ClipboardFormats.TEXT, text.getBytes(StandardCharsets.UTF_8)));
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
            return List.of();
        }
    }

    @Override
    public void write(String mime, byte[] body) {
        Clipboard clipboard = clipboard();
        if (clipboard == null || mime == null || body == null) {
            return;
        }
        try {
            if (ClipboardFormats.TEXT.equals(mime)) {
                clipboard.setContents(new StringSelection(new String(body, StandardCharsets.UTF_8)), null);
            } else if (ClipboardFormats.PNG.equals(mime)) {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(body));
                if (image != null) {
                    ImageSelection selection = new ImageSelection(image);
                    clipboard.setContents(selection, selection);
                }
            }
        } catch (Exception ex) {
            // The desktop clipboard can reject a flavor. Leave the previous contents in place.
        }
    }

    private static Clipboard clipboard() {
        if (GraphicsEnvironment.isHeadless()) {
            return null;
        }
        try {
            return Toolkit.getDefaultToolkit().getSystemClipboard();
        } catch (Exception ex) {
            return null;
        }
    }

    private static byte[] pngBytes(Object value) throws Exception {
        if (!(value instanceof Image image)) {
            return null;
        }
        BufferedImage buffered = image instanceof BufferedImage ready ? ready : copy(image);
        if (buffered == null) {
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(buffered, "png", out)) {
            return null;
        }
        return out.toByteArray();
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
