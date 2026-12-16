package io.github.connellite.proxy.tunnel.clipboard;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * The registered PNG format works without desktop codecs. CF_DIB is for bitmap-only applications.
 */
@Slf4j
@UtilityClass
final class WindowsBitmap {
    private static final long SIGNATURE = 0x89504e470d0a1a0aL;
    private static final int HEADER = 40;

    // GlobalSize can include padding. Stop at IEND to preserve the sender's fingerprint.
    static byte[] pngPayload(byte[] data) {
        ByteBuffer in = ByteBuffer.wrap(data);
        if (data.length < 33 || in.getLong() != SIGNATURE || in.getInt() != 13 || in.getInt() != 0x49484452
                || !AwtClipboardAccess.validSize(in.getInt(), in.getInt())) {
            return null;
        }
        in.position(33);
        boolean pixels = false;
        while (in.remaining() >= 12) {
            int length = in.getInt();
            int type = in.getInt();
            if (length < 0 || length > in.remaining() - 4) {
                return null;
            }
            in.position(in.position() + length + 4);
            if (type == 0x49444154) {
                pixels = true;
            } else if (type == 0x49454e44 && length == 0 && pixels) {
                return in.hasRemaining() ? Arrays.copyOf(data, in.position()) : data;
            }
        }
        return null;
    }

    static byte[] toPng(byte[] dib) {
        if (dib.length < HEADER) {
            return null;
        }
        ByteBuffer in = ByteBuffer.wrap(dib).order(ByteOrder.LITTLE_ENDIAN);
        int offset = in.getInt(0);
        int width = in.getInt(4);
        int rows = in.getInt(8);
        int height = Math.abs(rows);
        int bits = in.getShort(14);
        if (offset < HEADER || !AwtClipboardAccess.validSize(width, height)
                || (bits != 24 && bits != 32) || in.getInt(16) != 0 || in.getInt(32) != 0) {
            return null;
        }
        int stride = (width * (bits / 8) + 3) & ~3;
        if (offset + (long) stride * height > dib.length) {
            return null;
        }
        try {
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < height; y++) {
                int pos = offset + (rows > 0 ? height - 1 - y : y) * stride;
                for (int x = 0; x < width; x++, pos += bits / 8) {
                    int rgb = (dib[pos] & 255) | ((dib[pos + 1] & 255) << 8) | ((dib[pos + 2] & 255) << 16);
                    image.setRGB(x, y, rgb);
                }
            }
            return AwtClipboardAccess.shared().pngBytes(image);
        } catch (Exception | LinkageError | java.awt.AWTError ex) {
            log.warn("Cannot convert Windows bitmap to PNG ({})", ex.getClass().getName());
            return null;
        }
    }

    static byte[] toDib(byte[] png) {
        try {
            BufferedImage image = AwtClipboardAccess.readPng(png);
            if (image == null) {
                return null;
            }
            int width = image.getWidth();
            int height = image.getHeight();
            int size = width * height * 4;
            if (size + HEADER > ClipboardFormats.HARD_MAX) {
                return null;
            }
            ByteBuffer out = ByteBuffer.allocate(HEADER + size).order(ByteOrder.LITTLE_ENDIAN);
            out.putInt(HEADER).putInt(width).putInt(height).putShort((short) 1).putShort((short) 32);
            out.putInt(0).putInt(size).position(HEADER);
            for (int y = height - 1; y >= 0; y--) {
                for (int x = 0; x < width; x++) {
                    out.putInt(image.getRGB(x, y) & 0x00ffffff);
                }
            }
            return out.array();
        } catch (Exception | LinkageError | java.awt.AWTError ex) {
            log.warn("Publishing PNG without optional Windows bitmap ({})", ex.getClass().getName());
            return null;
        }
    }
}
