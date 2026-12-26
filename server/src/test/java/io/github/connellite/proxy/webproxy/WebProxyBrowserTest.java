package io.github.connellite.proxy.webproxy;

import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.service.ProxyAllowCatalog;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.service.UpstreamProxyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfSystemProperty(named = "webproxy.browser", matches = "true")
class WebProxyBrowserTest {
    @Test
    void browserRequests() throws Exception {
        var settings = new AppSettings();
        settings.setWebProxyHttpTestMode(true);
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            settings.setWebProxyPort(socket.getLocalPort());
        }
        var user = new AuthenticatedSession("id", "reader", -1, -1, -1, Set.of());
        var auth = mock(ProxyAuthService.class);
        when(auth.authenticateWebProxy("reader", "pass")).thenReturn(Optional.of(user));
        var metrics = mock(ProxyMetrics.class);
        when(metrics.track(any(), eq(user))).thenReturn(true);
        when(metrics.allowMoreTraffic(user)).thenReturn(true);
        var config = mock(SettingsService.class);
        when(config.get()).thenReturn(settings);
        var route = mock(UpstreamProxyService.class);
        var connector = new OutboundConnector(route, new ProxyProperties(), config, null);
        var runtime = new WebProxyRuntime(auth, metrics, new ProxyAllowCatalog(null, null), connector);
        try {
            runtime.start(settings);
            Path log = Path.of("target/web-probe/output.log");
            Process process = new ProcessBuilder("node", "src/test/webproxy/probe.mjs",
                    String.valueOf(settings.getWebProxyPort())).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            try {
                assertTrue(process.waitFor(90, TimeUnit.SECONDS));
                assertEquals(0, process.exitValue(), Files.readString(log));
            } finally {
                if (process.isAlive()) process.destroyForcibly();
            }
        } finally {
            runtime.stop();
        }
    }
}
