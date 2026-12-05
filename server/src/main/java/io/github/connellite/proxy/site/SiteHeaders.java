package io.github.connellite.proxy.site;

import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Request headers a published site sets toward its upstream, the defaults of a new site,
 * and the values filled from the accepted connection.
 */
public final class SiteHeaders {

    public static final String REMOTE_ADDR = "$remote_addr";
    public static final String HOST = "$host";
    public static final String SCHEME = "$scheme";

    public static final int MAX_NAME_LENGTH = 256;
    public static final int MAX_VALUE_LENGTH = 512;

    /** The proxy sets these itself: Host is the upstream name, the rest frame the message. */
    private static final Set<String> RESERVED = Set.of("host", "connection", "content-length", "transfer-encoding");

    private static final String TOKEN_SYMBOLS = "!#$%&'*+-.^_`|~";

    private SiteHeaders() {
    }

    /** Inserted for a new site; each can be removed. */
    public static List<Rule> defaults() {
        return List.of(
                new Rule("X-Real-IP", REMOTE_ADDR),
                new Rule("X-Forwarded-For", REMOTE_ADDR),
                new Rule("X-Forwarded-Proto", SCHEME),
                new Rule("X-Forwarded-Host", HOST));
    }

    public static String validName(String raw) {
        String name = StringUtils.trimToNull(raw);
        if (name == null) {
            throw new IllegalArgumentException("Header name is required");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Header name is longer than " + MAX_NAME_LENGTH + " characters");
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean token = c < 128 && (Character.isLetterOrDigit(c) || TOKEN_SYMBOLS.indexOf(c) >= 0);
            if (!token) {
                throw new IllegalArgumentException("Header name \"" + name + "\" has a character HTTP does not allow");
            }
        }
        if (RESERVED.contains(name.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException(name + " is set by the proxy and cannot be listed");
        }
        return name;
    }

    public static String validValue(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() > MAX_VALUE_LENGTH) {
            throw new IllegalArgumentException("Header value is longer than " + MAX_VALUE_LENGTH + " characters");
        }
        if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Header value cannot contain a line break");
        }
        return value;
    }

    /** {@code scheme} is always {@code https}: the site listener only accepts TLS. */
    public static String expand(String template, String remoteAddr, String host) {
        if (template.indexOf('$') < 0) {
            return template;
        }
        return template
                .replace(REMOTE_ADDR, remoteAddr == null ? "" : remoteAddr)
                .replace(HOST, host)
                .replace(SCHEME, "https");
    }

    public record Rule(String name, String value) {
    }
}
