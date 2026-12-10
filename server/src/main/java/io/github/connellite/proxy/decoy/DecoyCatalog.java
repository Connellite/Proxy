package io.github.connellite.proxy.decoy;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.service.SettingsService;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders the decoy directory into a path map. A client outside the allow list is answered only
 * when the flag is on and at least one page rendered.
 */
@Slf4j
@Component
@Order(5)
public class DecoyCatalog implements DecoySite, ApplicationRunner {

    private static final String INDEX = "index.md";

    private final DecoyFiles files;
    private final DecoyHtml html = new DecoyHtml();
    private final SettingsService settingsService;

    private volatile Snapshot snapshot = Snapshot.empty();
    private volatile boolean enabled;
    private volatile String title;

    @Autowired
    public DecoyCatalog(DecoyFiles files, SettingsService settingsService) {
        this.files = files;
        this.settingsService = settingsService;
    }

    /**
     * Tests pass the flag in directly and do not touch the database.
     */
    DecoyCatalog(DecoyFiles files) {
        this(files, null);
    }

    @Override
    public void run(ApplicationArguments args) {
        reloadFromSettings();
    }

    public void reloadFromSettings() {
        AppSettings settings = settingsService.get();
        reload(settings.isDecoyEnabled(), settings.getDecoyTitle());
    }

    public synchronized void saveSettings(boolean enabled, String title) {
        String stored = StringUtils.trimToNull(title);
        AppSettings settings = settingsService.get();
        settings.setDecoyEnabled(enabled);
        settings.setDecoyTitle(stored);
        settingsService.save(settings);
        reload(enabled, stored);
    }

    public synchronized void savePage(String originalName, byte[] bytes) {
        String name = DecoyFiles.pageFileName(originalName);
        String text = text(bytes);
        if (text.isBlank()) {
            throw new IllegalArgumentException("Page file is empty");
        }
        if (isHtml(name)) {
            html.prepareHtml(text);
        } else {
            StoredFavicon icon = currentFavicon();
            html.page(text, INDEX.equals(name), currentFallback(text, name), href(icon), type(icon));
        }
        try {
            files.writePage(name, bytes);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not store the page", ex);
        }
        reload(enabled, title);
    }

    public synchronized void deletePage(String name) {
        try {
            files.deletePage(name);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not delete the page", ex);
        }
        reload(enabled, title);
    }

    public synchronized void saveImage(String originalName, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Image file is empty");
        }
        try {
            files.writeImage(originalName, bytes);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not store the image", ex);
        }
        reload(enabled, title);
    }

    public synchronized void deleteImage(String name) {
        try {
            files.deleteImage(name);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not delete the image", ex);
        }
        reload(enabled, title);
    }

    public synchronized void saveFavicon(String originalName, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Favicon file is empty");
        }
        DecoyFiles.faviconExtension(originalName);
        try {
            files.writeFavicon(originalName, bytes);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not store the favicon", ex);
        }
        reload(enabled, title);
    }

    public synchronized void deleteFavicon() {
        try {
            files.deleteFavicon();
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not delete the favicon", ex);
        }
        reload(enabled, title);
    }

    public synchronized void reload(boolean enabled, String title) {
        this.enabled = enabled;
        this.title = StringUtils.trimToNull(title);
        try {
            snapshot = render();
        } catch (IOException ex) {
            log.warn("Decoy site was not loaded: {}", ex.toString());
            snapshot = Snapshot.empty();
        }
    }

    @Override
    public boolean active() {
        return snapshot.active;
    }

    @Override
    public DecoyAnswer answer(HttpMethod method, String uri) {
        return snapshot.answer(method, uri);
    }

    private Snapshot render() throws IOException {
        List<StoredPage> pages = files.pages();
        StoredFavicon favicon = files.favicon();
        String faviconHref = href(favicon);
        String faviconType = type(favicon);
        String homeMarkdown = null;
        for (StoredPage page : pages) {
            if (INDEX.equals(page.name())) {
                homeMarkdown = text(page.bytes());
                break;
            }
        }
        String fallback = html.fallbackTitle(title, homeMarkdown);
        Map<String, byte[]> rendered = new LinkedHashMap<>();
        for (StoredPage page : pages) {
            String markdown = text(page.bytes());
            if (markdown.isBlank()) {
                log.warn("Decoy page {} skipped: empty", page.name());
                continue;
            }
            try {
                String document = isHtml(page.name())
                        ? html.prepareHtml(markdown)
                        : html.page(markdown, INDEX.equals(page.name()), fallback, faviconHref, faviconType);
                rendered.put(page.name(), document.getBytes(StandardCharsets.UTF_8));
            } catch (RuntimeException ex) {
                log.warn("Decoy page {} skipped: {}", page.name(), ex.toString());
            }
        }
        Map<String, String> imageTypes = new LinkedHashMap<>();
        for (StoredPage image : files.images()) {
            imageTypes.put(image.name(), DecoyFiles.imageContentType(image.name()));
        }
        byte[] notFound = html.notFound(faviconHref, faviconType).getBytes(StandardCharsets.UTF_8);
        byte[] icon = favicon == null ? null : favicon.bytes();
        String iconName = favicon == null ? null : favicon.name();
        return new Snapshot(enabled && !rendered.isEmpty(), rendered, notFound, icon, iconName, faviconType, imageTypes, files);
    }

    private String currentFallback(String incoming, String name) {
        String home = INDEX.equals(name) ? incoming : homeMarkdown();
        return html.fallbackTitle(title, home);
    }

    private String homeMarkdown() {
        try {
            for (StoredPage page : files.pages()) {
                if (INDEX.equals(page.name())) {
                    return text(page.bytes());
                }
            }
        } catch (IOException ex) {
            log.warn("Decoy home page was not read: {}", ex.toString());
        }
        return null;
    }

    private StoredFavicon currentFavicon() {
        try {
            return files.favicon();
        } catch (IOException ex) {
            return null;
        }
    }

    private static String href(StoredFavicon favicon) {
        return favicon == null ? null : "/" + favicon.name();
    }

    private static String type(StoredFavicon favicon) {
        return favicon == null ? null : favicon.contentType();
    }

    private static String text(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static boolean isHtml(String name) {
        return name != null && name.regionMatches(true, name.length() - 5, ".html", 0, 5);
    }

    private record Snapshot(boolean active,
                            Map<String, byte[]> pages,
                            byte[] notFound,
                            byte[] favicon,
                            String faviconName,
                            String faviconType,
                            Map<String, String> images,
                            DecoyFiles files) {

        private static Snapshot empty() {
            return new Snapshot(false, Map.of(), new byte[0], null, null, null, Map.of(), null);
        }

        private DecoyAnswer answer(HttpMethod method, String uri) {
            if (HttpMethod.OPTIONS.equals(method)) {
                if ("*".equals(uri) || exists(uri)) {
                    return new DecoyAnswer(HttpResponseStatus.OK, null, new byte[0]);
                }
                return html(HttpResponseStatus.NOT_FOUND, notFound);
            }
            if (!HttpMethod.GET.equals(method) && !HttpMethod.HEAD.equals(method)) {
                return new DecoyAnswer(HttpResponseStatus.METHOD_NOT_ALLOWED, "text/html; charset=UTF-8", new byte[0]);
            }
            String path = path(uri);
            if (favicon != null && path.equals("/" + faviconName)) {
                return new DecoyAnswer(HttpResponseStatus.OK, faviconType, favicon);
            }
            String segment = segment(path);
            if (segment != null && images.containsKey(segment)) {
                byte[] image = readImage(segment);
                if (image == null) {
                    return html(HttpResponseStatus.NOT_FOUND, notFound);
                }
                return new DecoyAnswer(HttpResponseStatus.OK, images.get(segment), image);
            }
            byte[] page = pageBytes(path);
            if (page == null) {
                return html(HttpResponseStatus.NOT_FOUND, notFound);
            }
            return html(HttpResponseStatus.OK, page);
        }

        private boolean exists(String uri) {
            String path = path(uri);
            if (favicon != null && path.equals("/" + faviconName)) {
                return true;
            }
            String name = segment(path);
            if (name != null && images.containsKey(name) && readImage(name) != null) {
                return true;
            }
            return pageBytes(path) != null;
        }

        private byte[] readImage(String name) {
            try {
                return files.readImage(name);
            } catch (IOException ex) {
                return null;
            }
        }

        private byte[] pageBytes(String path) {
            String value = path;
            if (value.length() > 1 && value.endsWith("/")) {
                value = value.substring(0, value.length() - 1);
            }
            if ("/".equalsIgnoreCase(value) || "/index".equalsIgnoreCase(value)) {
                byte[] htmlPage = pages.get("index.html");
                return htmlPage != null ? htmlPage : pages.get("index.md");
            }
            if (!value.startsWith("/") || value.indexOf('/', 1) >= 0) {
                return null;
            }
            String name = value.substring(1);
            if (!DecoyFiles.isPageStem(name)) {
                return null;
            }
            if (pages.containsKey(name)) {
                return pages.get(name);
            }
            if (name.regionMatches(true, Math.max(0, name.length() - 5), ".html", 0, 5)
                    || name.regionMatches(true, Math.max(0, name.length() - 3), ".md", 0, 3)) {
                return null;
            }
            byte[] htmlPage = pages.get(name + ".html");
            return htmlPage != null ? htmlPage : pages.get(name + ".md");
        }

        private static String segment(String path) {
            String value = path;
            if (value.length() > 1 && value.endsWith("/")) {
                value = value.substring(0, value.length() - 1);
            }
            if (!value.startsWith("/") || value.indexOf('/', 1) >= 0) {
                return null;
            }
            String name = value.substring(1);
            return name.isEmpty() ? null : name;
        }

        private static DecoyAnswer html(HttpResponseStatus status, byte[] body) {
            return new DecoyAnswer(status, "text/html; charset=UTF-8", body);
        }

        private static String path(String uri) {
            if (uri == null || uri.isBlank()) {
                return "/";
            }
            try {
                String raw = URI.create(uri).getRawPath();
                if (raw == null || raw.isEmpty()) {
                    return "/";
                }
                return raw;
            } catch (IllegalArgumentException ex) {
                return "/";
            }
        }
    }
}
