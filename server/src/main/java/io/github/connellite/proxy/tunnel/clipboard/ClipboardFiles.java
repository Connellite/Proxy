package io.github.connellite.proxy.tunnel.clipboard;

import io.github.connellite.proxy.tunnel.TunnelFrames;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.experimental.UtilityClass;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Local files taken from a desktop {@code text/uri-list} or a Java file list.
 */
@UtilityClass
final class ClipboardFiles {

    static byte[] fromTransferable(Transferable contents) {
        List<Path> paths = paths(contents);
        if (paths.isEmpty()) {
            return null;
        }
        return encode(paths);
    }

    static List<File> materialize(byte[] body) throws IOException {
        List<NamedBytes> files = decode(body);
        if (files.isEmpty()) {
            return List.of();
        }
        Path directory = Files.createTempDirectory("tunnel-clipboard-");
        List<File> created = new ArrayList<>();
        for (NamedBytes file : files) {
            Path target = directory.resolve(file.name());
            if (!target.normalize().startsWith(directory)) {
                continue;
            }
            Files.write(target, file.body());
            created.add(target.toFile());
        }
        return List.copyOf(created);
    }

    static byte[] encode(List<Path> paths) {
        List<NamedBytes> files = new ArrayList<>();
        long total = 0;
        for (Path path : paths) {
            if (path == null || !Files.isRegularFile(path)) {
                continue;
            }
            String name = safeName(path.getFileName().toString());
            if (name == null) {
                continue;
            }
            long size;
            try {
                size = Files.size(path);
            } catch (IOException ex) {
                continue;
            }
            if (size < 0 || size > ClipboardFormats.HARD_MAX || total + size > ClipboardFormats.HARD_MAX) {
                continue;
            }
            try {
                files.add(new NamedBytes(name, Files.readAllBytes(path)));
                total += size;
            } catch (IOException ex) {
                // Skip a file that disappeared between the size check and the read.
            }
        }
        if (files.isEmpty()) {
            return null;
        }
        ByteBuf buf = Unpooled.buffer();
        try {
            buf.writeShort(files.size());
            for (NamedBytes file : files) {
                TunnelFrames.putString(buf, file.name());
                buf.writeInt(file.body().length);
                buf.writeBytes(file.body());
            }
            byte[] out = new byte[buf.readableBytes()];
            buf.readBytes(out);
            return out;
        } finally {
            buf.release();
        }
    }

    static List<NamedBytes> decode(byte[] body) {
        if (body == null || body.length < 2) {
            return List.of();
        }
        ByteBuf buf = Unpooled.wrappedBuffer(body);
        try {
            int count = buf.readUnsignedShort();
            if (count < 1 || count > 64) {
                return List.of();
            }
            List<NamedBytes> files = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String name = safeName(TunnelFrames.readString(buf));
                if (name == null || buf.readableBytes() < 4) {
                    return List.of();
                }
                int size = buf.readInt();
                if (size < 0 || size > buf.readableBytes() || size > ClipboardFormats.HARD_MAX) {
                    return List.of();
                }
                byte[] bytes = new byte[size];
                buf.readBytes(bytes);
                files.add(new NamedBytes(name, bytes));
            }
            return List.copyOf(files);
        } catch (RuntimeException ex) {
            return List.of();
        } finally {
            buf.release();
        }
    }

    private static List<Path> paths(Transferable contents) {
        try {
            if (contents.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                Object value = contents.getTransferData(DataFlavor.javaFileListFlavor);
                if (value instanceof List<?> list) {
                    List<Path> paths = new ArrayList<>();
                    for (Object item : list) {
                        if (item instanceof File file) {
                            paths.add(file.toPath());
                        }
                    }
                    if (!paths.isEmpty()) {
                        return paths;
                    }
                }
            }
        } catch (IOException | UnsupportedFlavorException ex) {
            // Fall through to text/uri-list.
        }
        DataFlavor[] flavors = contents.getTransferDataFlavors();
        if (flavors == null) {
            return List.of();
        }
        for (DataFlavor flavor : flavors) {
            String mime = flavor.getMimeType();
            if (mime == null || !mime.startsWith("text/uri-list")) {
                continue;
            }
            try {
                Object raw = contents.getTransferData(flavor);
                String text = asText(raw);
                List<Path> paths = fileUris(text);
                if (!paths.isEmpty()) {
                    return paths;
                }
            } catch (IOException | UnsupportedFlavorException | ClassCastException ex) {
                // Another representation of the same list may still be readable.
            }
        }
        return List.of();
    }

    private static String asText(Object value) throws IOException {
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof Reader reader) {
            char[] chars = new char[4096];
            StringBuilder out = new StringBuilder();
            int read;
            while ((read = reader.read(chars)) >= 0) {
                out.append(chars, 0, read);
            }
            return out.toString();
        }
        if (value instanceof InputStream input) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        return "";
    }

    private static List<Path> fileUris(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<Path> paths = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            try {
                URI uri = URI.create(trimmed);
                if (!"file".equalsIgnoreCase(uri.getScheme())) {
                    continue;
                }
                paths.add(Path.of(uri));
            } catch (IllegalArgumentException ex) {
                // Skip a line that is not a file URI.
            }
        }
        return paths;
    }

    static String safeName(String name) {
        if (name == null || name.isBlank() || name.equals(".") || name.equals("..")) {
            return null;
        }
        if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0) {
            return null;
        }
        return name;
    }

    record NamedBytes(String name, byte[] body) {
    }
}
