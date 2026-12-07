package io.github.connellite.proxy.decoy;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Flat files of the decoy site under {@code {dataDir}/decoy}. Names stay a single path segment.
 */
@Component
public class DecoyFiles {

    static final String DIRECTORY = "decoy";
    private static final Pattern PAGE_NAME = Pattern.compile("^[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]*\\.(?i:md|html)$");
    private static final Pattern IMAGE_NAME = Pattern.compile("^[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]*\\.(?i:png|jpe?g|gif|webp|svg)$");
    private static final Pattern STEM_PAGE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");
    private static final Map<String, String> FAVICON_TYPES = Map.of(
            "ico", "image/x-icon",
            "png", "image/png",
            "svg", "image/svg+xml",
            "gif", "image/gif",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp");

    private final Path root;

    public DecoyFiles(@Qualifier("dataDir") Path dataDir) {
        this.root = dataDir.toAbsolutePath().normalize().resolve(DIRECTORY);
    }

    public Path directory() {
        return root;
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public static boolean isPageStem(String stem) {
        return stem != null && STEM_PAGE.matcher(stem).matches() && !stem.contains("..");
    }

    public void writePage(String originalName, byte[] bytes) throws IOException {
        String name = pageFileName(originalName);
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Page file is empty");
        }
        writeAtomically(root.resolve(name), bytes);
    }

    public void deletePage(String name) throws IOException {
        String file = pageFileName(name);
        Path path = root.resolve(file);
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Page not found");
        }
        Files.delete(path);
    }

    public void writeFavicon(String originalName, byte[] bytes) throws IOException {
        String extension = faviconExtension(originalName);
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Favicon file is empty");
        }
        Path target = root.resolve("favicon." + extension);
        writeAtomically(target, bytes);
        deleteOtherFavicons(target.getFileName().toString());
    }

    public void deleteFavicon() throws IOException {
        if (!Files.isDirectory(root)) {
            return;
        }
        boolean deleted = false;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
            for (Path path : stream) {
                if (isFavicon(path.getFileName().toString())) {
                    Files.deleteIfExists(path);
                    deleted = true;
                }
            }
        }
        if (!deleted) {
            throw new IllegalArgumentException("Favicon not found");
        }
    }

    public List<StoredPage> pages() throws IOException {
        return list(PAGE_NAME, false);
    }

    private List<StoredPage> list(Pattern names, boolean skipBytes) throws IOException {
        List<StoredPage> found = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return found;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
            for (Path path : stream) {
                String name = path.getFileName().toString();
                if (!Files.isRegularFile(path) || !names.matcher(name).matches() || name.contains("..") || isFavicon(name)) {
                    continue;
                }
                byte[] bytes = skipBytes ? new byte[0] : Files.readAllBytes(path);
                found.add(new StoredPage(name, bytes, Files.size(path), Files.getLastModifiedTime(path).toInstant()));
            }
        }
        found.sort(Comparator.comparing(StoredPage::name));
        return found;
    }

    public StoredFavicon favicon() throws IOException {
        if (!Files.isDirectory(root)) {
            return null;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
            for (Path path : stream) {
                String name = path.getFileName().toString();
                if (!Files.isRegularFile(path) || !isFavicon(name)) {
                    continue;
                }
                String extension = name.substring("favicon.".length());
                return new StoredFavicon(name, FAVICON_TYPES.get(extension), Files.readAllBytes(path),
                        Files.size(path), Files.getLastModifiedTime(path).toInstant());
            }
        }
        return null;
    }

    static String pageFileName(String original) {
        String name = baseName(original);
        if (name.contains("..") || !PAGE_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Page file name must be a single .md or .html segment");
        }
        return name;
    }

    /**
     * Browsers often send {@code C:\fakepath\name.png}. Only the last segment is stored.
     */
    static String baseName(String original) {
        if (original == null || original.isBlank()) {
            return "";
        }
        String name = original.trim();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1).trim();
        }
        return name;
    }

    public void writeImage(String originalName, byte[] bytes) throws IOException {
        String name = imageFileName(originalName);
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Image file is empty");
        }
        writeAtomically(root.resolve(name), bytes);
    }

    public void deleteImage(String name) throws IOException {
        String file = imageFileName(name);
        Path path = root.resolve(file);
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("Image not found");
        }
        Files.delete(path);
    }

    public byte[] readImage(String name) throws IOException {
        String file = imageFileName(name);
        Path path = root.resolve(file);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        return Files.readAllBytes(path);
    }

    public List<StoredPage> images() throws IOException {
        return list(IMAGE_NAME, true);
    }

    static String faviconExtension(String original) {
        String base = baseName(original);
        if (base.isEmpty() || base.contains("..")) {
            throw new IllegalArgumentException("Favicon must be .ico, .png, .svg, .gif, .jpg, .jpeg or .webp");
        }
        String name = base.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            throw new IllegalArgumentException("Favicon must be .ico, .png, .svg, .gif, .jpg, .jpeg or .webp");
        }
        String extension = name.substring(dot + 1);
        if (!FAVICON_TYPES.containsKey(extension)) {
            throw new IllegalArgumentException("Favicon must be .ico, .png, .svg, .gif, .jpg, .jpeg or .webp");
        }
        return extension;
    }

    static String contentType(String extension) {
        return FAVICON_TYPES.get(extension);
    }

    static String imageFileName(String original) {
        String name = baseName(original);
        if (name.contains("..")
                || name.toLowerCase(Locale.ROOT).startsWith("favicon.")
                || !IMAGE_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Image file name must be a single .png, .jpg, .jpeg, .gif, .webp or .svg segment");
        }
        return name;
    }

    static String imageContentType(String name) {
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return FAVICON_TYPES.get(extension);
    }

    private void deleteOtherFavicons(String keep) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
            for (Path path : stream) {
                String name = path.getFileName().toString();
                if (isFavicon(name) && !name.equals(keep)) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    private static boolean isFavicon(String name) {
        if (!name.startsWith("favicon.") || name.endsWith(".writing")) {
            return false;
        }
        return FAVICON_TYPES.containsKey(name.substring("favicon.".length()).toLowerCase(Locale.ROOT));
    }

    private void writeAtomically(Path target, byte[] bytes) throws IOException {
        Files.createDirectories(root);
        Path tmp = target.resolveSibling(target.getFileName().toString() + ".writing");
        Files.write(tmp, bytes);
        try {
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            Files.deleteIfExists(tmp);
            throw ex;
        }
    }
}
