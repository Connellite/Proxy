package io.github.connellite.proxy.decoy;

import org.apache.commons.lang3.StringUtils;
import org.commonmark.node.Heading;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.commonmark.renderer.text.TextContentRenderer;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.DocumentType;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Entities;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * One HTML document from a Markdown page. Local {@code .md} links become site paths.
 */
public final class DecoyHtml {

    static final String FALLBACK_TITLE = "Home";
    private static final String NOT_FOUND_TITLE = "Not found";
    private static final String STYLE = "body{font-family:system-ui,-apple-system,\"Segoe UI\",sans-serif;"
            + "line-height:1.5;margin:2rem auto;max-width:40rem;padding:0 1rem;color:#222}img{max-width:100%}";

    private final Parser parser = Parser.builder().build();
    private final HtmlRenderer renderer = HtmlRenderer.builder().build();
    private final TextContentRenderer text = TextContentRenderer.builder().build();

    public String page(String markdown, boolean home, String fallbackTitle, String faviconHref, String faviconType) {
        Node document = parser.parse(markdown == null ? "" : markdown);
        rewriteLinks(document);
        String heading = firstHeading(document);
        String title = home || heading == null ? fallbackTitle : heading;
        String body = renderer.render(document);
        return document(title, faviconHref, faviconType, article -> article.html(body));
    }

    /**
     * Title used when a page has no heading of its own: the configured title, the home page's
     * first heading, or {@link #FALLBACK_TITLE}.
     */
    public String fallbackTitle(String configuredTitle, String homeMarkdown) {
        if (StringUtils.isNotBlank(configuredTitle)) {
            return configuredTitle.trim();
        }
        if (StringUtils.isNotBlank(homeMarkdown)) {
            String heading = firstHeading(parser.parse(homeMarkdown));
            if (heading != null) {
                return heading;
            }
        }
        return FALLBACK_TITLE;
    }

    public String notFound(String faviconHref, String faviconType) {
        return document(NOT_FOUND_TITLE, faviconHref, faviconType, article -> article.appendElement("p").text(NOT_FOUND_TITLE));
    }

    /**
     * Rewrites a link that points at a single local Markdown file. Anything else is returned unchanged.
     */
    public static String rewriteHref(String href) {
        if (href == null || href.isBlank()) {
            return href;
        }
        URI uri;
        try {
            uri = new URI(href.trim());
        } catch (URISyntaxException ex) {
            return href;
        }
        if (uri.isAbsolute() || uri.getRawAuthority() != null) {
            return href;
        }
        String path = uri.getPath();
        if (path == null || path.isEmpty()) {
            return href;
        }
        if (path.startsWith("./")) {
            path = path.substring(2);
        }
        String segment = path.startsWith("/") ? path.substring(1) : path;
        if (segment.isEmpty() || segment.indexOf('/') >= 0 || segment.contains("..") || !segment.endsWith(".md")) {
            return href;
        }
        String base = segment.substring(0, segment.length() - 3);
        String rewritten;
        if (base.isEmpty() || "index".equalsIgnoreCase(base)) {
            rewritten = "/";
        } else if (!DecoyFiles.isPageStem(base)) {
            return href;
        } else {
            rewritten = "/" + base;
        }
        try {
            return new URI(null, null, rewritten, uri.getQuery(), uri.getFragment()).toString();
        } catch (URISyntaxException ex) {
            return href;
        }
    }

    private static void rewriteLinks(Node node) {
        Node child = node.getFirstChild();
        while (child != null) {
            if (child instanceof Link link) {
                link.setDestination(rewriteHref(link.getDestination()));
            }
            rewriteLinks(child);
            child = child.getNext();
        }
    }

    private String firstHeading(Node document) {
        Node node = document.getFirstChild();
        while (node != null) {
            if (node instanceof Heading heading) {
                String value = text.render(heading).trim();
                return value.isEmpty() ? null : value;
            }
            node = node.getNext();
        }
        return null;
    }

    private static String document(String title, String faviconHref, String faviconType, Consumer<Element> fill) {
        Document doc = Document.createShell("");
        doc.outputSettings()
                .syntax(Document.OutputSettings.Syntax.html)
                .escapeMode(Entities.EscapeMode.base)
                .charset(StandardCharsets.UTF_8)
                .prettyPrint(false);
        doc.prependChild(new DocumentType("html", "", ""));
        Element head = doc.head();
        head.appendElement("meta").attr("charset", "utf-8");
        head.appendElement("meta").attr("name", "viewport").attr("content", "width=device-width, initial-scale=1");
        head.appendElement("title").text(title == null ? "" : title);
        // The path has to end with the real extension. Chromium will not draw an SVG served as /favicon.ico.
        if (StringUtils.isNotBlank(faviconHref) && StringUtils.isNotBlank(faviconType)) {
            head.appendElement("link")
                    .attr("rel", "icon")
                    .attr("href", faviconHref)
                    .attr("type", faviconType);
        }
        head.appendElement("style").appendChild(new DataNode(STYLE));
        Element article = doc.body().appendElement("article");
        fill.accept(article);
        return doc.outerHtml();
    }
}
