package io.github.connellite.proxy.webproxy;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class WebProxyAssetsTest {
    @Test
    void verifiesBrowserFilesAndRejectsBrokenDistributions() throws IOException {
        var files = new HashMap<String, byte[]>();
        WebProxyAssets.load(files);
        assertTrue(files.containsKey("/index.html"));
        assertFalse(files.containsKey("/wisp/server.js"));
        assertTrue(files.keySet().stream().noneMatch(path -> path.endsWith(".properties")));
        String controller = "/vendor/controller/controller.api.js";
        byte[] api = files.remove(controller);
        assertTrue(assertThrows(IOException.class, () -> WebProxyAssets.validate(files))
                .getMessage().contains(controller));
        files.put(controller, api);
        files.put("/vendor/scramjet/scramjet.wasm", new byte[128]);
        assertTrue(assertThrows(IOException.class, () -> WebProxyAssets.validate(files))
                .getMessage().contains("scramjet.wasm"));
    }
}
