package io.github.connellite.proxy.webproxy;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

@Slf4j
@UtilityClass
public final class WebProxyAssets {

    static final Set<String> LOGIN_ASSETS = Set.of(
            "/css/base.css", "/css/login.css", "/proxyLogin/proxyLogin.nocache.js");

    private static final List<String> REQUIRED_VERSION_KEYS = List.of(
            "phosphur", "scramjet", "controller", "libcurl", "wisp", "tls");

    private static final List<String> SCRAMJET_FILES = List.of("scramjet.js", "scramjet.wasm");

    private static final List<String> REQUIRED_ASSETS = List.of(
            "/index.html", "/sw.js", "/transport.js", "/client.js",
            "/vendor/controller/controller.api.js", "/vendor/controller/controller.sw.js",
            "/vendor/controller/controller.inject.js", "/vendor/transports/libcurl.js",
            "/vendor/scramjet/scramjet.js", "/vendor/scramjet/scramjet.wasm");

    public static String versions() throws IOException {
        Properties versions = new Properties();
        try (var input = new ClassPathResource("webproxy/versions.properties").getInputStream()) {
            versions.load(input);
        }
        for (String name : REQUIRED_VERSION_KEYS) {
            if (versions.getProperty(name, "").isBlank()) {
                throw new IOException("Missing Web Proxy version for " + name);
            }
        }
        return "Phosphur " + versions.getProperty("phosphur") + " · Scramjet " + versions.getProperty("scramjet")
                + " · libcurl-transport " + versions.getProperty("libcurl") + " · wisp-js " + versions.getProperty("wisp");
    }

    static byte[] read(String path) throws IOException {
        try (var input = new ClassPathResource(path).getInputStream()) {
            byte[] data = input.readAllBytes();
            if (data.length == 0) throw new IOException("Empty Web Proxy resource " + path);
            return data;
        }
    }

    static void load(Map<String, byte[]> files) throws IOException {
        versions();
        // The build lists public assets so packaged applications never have to scan classpath directories.
        String index = new String(read("webproxy/www.list"), StandardCharsets.UTF_8);
        for (String name : index.lines().toList()) {
            files.put("/" + name, read("webproxy/www/" + name));
        }
        for (String file : SCRAMJET_FILES) {
            files.put("/vendor/scramjet/" + file, read("webproxy/scramjet/package/dist/" + file));
        }
        validate(files);
        for (String path : LOGIN_ASSETS) {
            // Maven adds compiled GWT resources during prepare-package, after the unit tests.
            if (new ClassPathResource("static" + path).exists()) {
                files.put(path, read("static" + path));
            } else {
                log.warn("Missing Web Proxy login asset {}. Run Maven package to build the login page.", path);
            }
        }
    }

    record Compressed(byte[] gzip, String etag) {
    }

    // Prepare large static bundles once per listener, outside the Netty request path.
    static Map<String, Compressed> compress(Map<String, byte[]> files) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
        var result = new HashMap<String, Compressed>();
        for (var entry : files.entrySet()) {
            String path = entry.getKey();
            byte[] body = entry.getValue();
            if (body.length < 4096 || LOGIN_ASSETS.contains(path)
                    || !(path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".wasm"))) {
                continue;
            }
            var buffer = new ByteArrayOutputStream();
            try (var gzip = new GZIPOutputStream(buffer)) {
                gzip.write(body);
            }
            // A weak validator covers both the identity and gzip representations.
            String etag = "W/\"" + HexFormat.of().formatHex(digest.digest(body)) + "\"";
            result.put(path, new Compressed(buffer.toByteArray(), etag));
        }
        return result;
    }

    static void validate(Map<String, byte[]> files) throws IOException {
        for (String path : REQUIRED_ASSETS) {
            byte[] data = files.get(path);
            if (data == null || data.length == 0) throw new IOException("Missing Web Proxy asset " + path);
        }
        byte[] wasm = files.get("/vendor/scramjet/scramjet.wasm");
        if (wasm.length < 8 || wasm[0] != 0 || wasm[1] != 'a' || wasm[2] != 's' || wasm[3] != 'm') {
            throw new IOException("Invalid scramjet.wasm");
        }
    }
}
