package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.HttpRequestHeader;
import io.github.connellite.proxy.repository.HttpRequestHeaderRepository;
#if SPRING_BOOT_3
import jakarta.annotation.PostConstruct;
#else
import javax.annotation.PostConstruct;
#endif
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HttpRequestHeaderService {

    private static final List<String> DEFAULT_HEADERS = List.of(
            "Via",
            "X-Forwarded-For",
            "Forwarded");

    private final HttpRequestHeaderRepository repository;

    /** Rules for Netty paths — no DB access. An empty value removes the header. */
    private volatile List<AppliedHeader> cached = List.of();

    @PostConstruct
    void loadOnStartup() {
        ensureDefaults();
        refreshCache();
    }

    @Transactional(readOnly = true)
    public List<HttpRequestHeader> findAll() {
        return repository.findAllByOrderByNameAsc();
    }

    /** Non-blocking for Netty. An empty value removes the header; a value replaces it. */
    public List<AppliedHeader> current() {
        return cached;
    }

    @Transactional
    public HttpRequestHeader add(String rawName, String rawValue) {
        String name = normalize(rawName);
        if (repository.existsByNameIgnoreCase(name)) {
            throw new IllegalArgumentException("Header already listed: " + name);
        }
        HttpRequestHeader saved = repository.save(new HttpRequestHeader(name, normalizeValue(rawValue)));
        refreshCache();
        return saved;
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new IllegalArgumentException("Strip header not found: " + id);
        }
        repository.deleteById(id);
        refreshCache();
    }

    @Transactional
    public void ensureDefaults() {
        if (repository.count() > 0) {
            return;
        }
        for (String name : DEFAULT_HEADERS) {
            if (!repository.existsByNameIgnoreCase(name)) {
                repository.save(new HttpRequestHeader(name));
            }
        }
    }

    @Transactional(readOnly = true)
    public void refreshCache() {
        List<AppliedHeader> next = new ArrayList<>();
        for (HttpRequestHeader header : repository.findAll()) {
            String name = StringUtils.trimToNull(header.getName());
            if (name != null) {
                next.add(new AppliedHeader(name, StringUtils.trimToNull(header.getValue())));
            }
        }
        cached = List.copyOf(next);
    }

    static String normalize(String rawName) {
        String name = StringUtils.trimToNull(rawName);
        if (name == null) {
            throw new IllegalArgumentException("Header name is required");
        }
        if (name.length() > 256) {
            throw new IllegalArgumentException("Header name is too long");
        }
        if (name.indexOf(':') >= 0 || name.indexOf(' ') >= 0 || name.indexOf('\t') >= 0) {
            throw new IllegalArgumentException("Header name must be a single token without ':' or spaces");
        }
        return name;
    }

    /** Empty and blank become {@code null}: the header is removed, not set to an empty string. */
    static String normalizeValue(String raw) {
        String value = StringUtils.trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (value.length() > 512) {
            throw new IllegalArgumentException("Header value is too long");
        }
        if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Header value cannot contain a line break");
        }
        return value;
    }

    /** One header rule. {@code value} is {@code null} when the header should be removed. */
    public record AppliedHeader(String name, String value) {
    }
}
