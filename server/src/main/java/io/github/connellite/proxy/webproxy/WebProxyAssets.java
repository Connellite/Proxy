package io.github.connellite.proxy.webproxy;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipInputStream;

@Slf4j
@UtilityClass
public final class WebProxyAssets {

    static final Set<String> LOGIN_ASSETS = Set.of(
            "/css/base.css", "/css/login.css", "/proxyLogin/proxyLogin.nocache.js");

    private static final List<String> REQUIRED_VERSION_KEYS = List.of(
            "phosphur", "scramjet", "controller", "libcurl", "wisp", "tls");

    private static final Set<String> ALLOWED_ZIP_FILES = Set.of(
            "favicon.ico", "manifest.webmanifest", "index.html", "client.js", "transport.js", "sw.js",
            "vendor/controller/controller.api.js", "vendor/controller/controller.inject.js",
            "vendor/controller/controller.sw.js", "vendor/transports/libcurl.js");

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
        try (var zip = new ZipInputStream(new ClassPathResource("webproxy/www.zip").getInputStream())) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (entry.isDirectory()) continue;
                if (name.startsWith("_astro/") || name.startsWith("icons/") || name.startsWith("images/")
                        || ALLOWED_ZIP_FILES.contains(name)) {
                    files.put("/" + name, zip.readAllBytes());
                }
            }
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
