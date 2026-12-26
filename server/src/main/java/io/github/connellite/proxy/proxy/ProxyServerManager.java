package io.github.connellite.proxy.proxy;

import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.proxy.http.HttpProxyServerInstance;
import io.github.connellite.proxy.proxy.http.HttpsProxyServerInstance;
import io.github.connellite.proxy.proxy.outbound.OutboundConnector;
import io.github.connellite.proxy.tls.TlsService;
import io.github.connellite.proxy.webproxy.WebProxyRuntime;
import io.github.connellite.proxy.proxy.socks.SocksProxyServer;
import io.github.connellite.proxy.proxy.ssh.SshProxyServer;
import io.github.connellite.proxy.tunnel.connection.TunnelClientRuntime;
import io.github.connellite.proxy.tunnel.relay.TunnelRelayRuntime;
import io.github.connellite.proxy.decoy.DecoySite;
import io.github.connellite.proxy.dns.server.DnsRuntime;
import io.github.connellite.proxy.dns.relay.tcp.TcpRuntime;
import io.github.connellite.proxy.service.HttpRequestHeaderService;
import io.github.connellite.proxy.service.ProxyAllowCatalog;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.service.UserConnectionLog;
import io.github.connellite.proxy.site.SiteRuntime;
import io.netty.handler.ssl.SslContext;
#if SPRING_BOOT_3
import jakarta.annotation.PreDestroy;
#else
import javax.annotation.PreDestroy;
#endif
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.StringJoiner;

@Slf4j
@Component
@Order(10)
public class ProxyServerManager implements ApplicationRunner {

    private final SettingsService settingsService;
    private final ProxyMetrics metrics;
    private final WebProxyRuntime webProxy;
    private final TlsService tlsService;
    private final SocksProxyServer socksProxyServer;
    private final SshProxyServer sshProxyServer;
    private final DnsRuntime dnsRuntime;
    private final ProxyAllowCatalog allowCatalog;
    private final TcpRuntime tcpRuntime;
    private final SiteRuntime siteRuntime;
    private final HttpProxyServerInstance httpServer;
    private final HttpsProxyServerInstance httpsServer;
    private final TunnelRelayRuntime tunnelRelayRuntime;
    private final TunnelClientRuntime tunnelClientRuntime;

    @Getter
    private volatile String lastError;

    public ProxyServerManager(SettingsService settingsService,
                              WebProxyRuntime webProxy,
                              ProxyMetrics metrics,
                              ProxyAuthService authService,
                              ProxyProperties properties,
                              TlsService tlsService,
                              SocksProxyServer socksProxyServer,
                              SshProxyServer sshProxyServer,
                              DnsRuntime dnsRuntime,
                              TcpRuntime tcpRuntime,
                              SiteRuntime siteRuntime,
                              OutboundConnector outboundConnector,
                              HttpRequestHeaderService requestHeaderService,
                              UserConnectionLog connectionLog,
                              ProxyAllowCatalog allowCatalog,
                              DecoySite decoySite,
                              TunnelRelayRuntime tunnelRelayRuntime,
                              TunnelClientRuntime tunnelClientRuntime) {
        this.settingsService = settingsService;
        this.webProxy = webProxy;
        this.metrics = metrics;
        this.tlsService = tlsService;
        this.socksProxyServer = socksProxyServer;
        this.sshProxyServer = sshProxyServer;
        this.dnsRuntime = dnsRuntime;
        this.tcpRuntime = tcpRuntime;
        this.siteRuntime = siteRuntime;
        this.allowCatalog = allowCatalog;
        this.tunnelRelayRuntime = tunnelRelayRuntime;
        this.tunnelClientRuntime = tunnelClientRuntime;
        this.httpServer = new HttpProxyServerInstance(
                authService, metrics, properties, outboundConnector, requestHeaderService, connectionLog, allowCatalog, decoySite);
        this.httpsServer = new HttpsProxyServerInstance(
                authService, metrics, properties, outboundConnector, requestHeaderService, connectionLog, allowCatalog, decoySite);
    }

    @Override
    public void run(ApplicationArguments args) {
        allowCatalog.reload();
        restart();
    }

    public synchronized void restart() {
        lastError = null;
        AppSettings settings = settingsService.get();
        shutdown();

        StringJoiner errors = new StringJoiner("; ");
        startListener("Web Proxy", settings.isWebProxyEnabled(), errors, () -> webProxy.start(settings));
        startListener("HTTP proxy", settings.isHttpEnabled(), errors, () ->
                httpServer.start(settings.getHttpBindHost(), settings.getHttpPort())
        );
        startListener("HTTPS proxy", settings.isHttpsEnabled(), errors, () -> {
            SslContext ssl = tlsService.serverContext(settings);
            httpsServer.start(settings.getHttpsBindHost(), settings.getHttpsPort(), ssl);
        });
        startListener("SOCKS4/5 proxy", settings.isSocksEnabled(), errors, () ->
                socksProxyServer.start(settings.getSocksBindHost(), settings.getSocksPort())
        );
        startListener("SSH tunnel proxy", settings.isSshEnabled(), errors, () ->
                sshProxyServer.start(settings.getSshBindHost(), settings.getSshPort())
        );
        startListener("DNS relay", true, errors, dnsRuntime::restartDns);
        startListener("TCP relay", true, errors, tcpRuntime::restart);
        startListener("DoH", true, errors, dnsRuntime::restartDoh);
        startListener("DoH3", true, errors, dnsRuntime::restartDoh3);
        startListener("DoT", true, errors, dnsRuntime::restartDot);
        startListener("DoQ", true, errors, dnsRuntime::restartDoq);
        startListener("HTTPS sites", true, errors, siteRuntime::restart);
        startListener("SSH bridge relay", settings.isTunnelRelayEnabled(), errors, () ->
                tunnelRelayRuntime.restart(settings)
        );
        startListener("SSH bridge client", settings.isTunnelClientEnabled(), errors, () ->
                tunnelClientRuntime.restart(settings)
        );
        if (errors.length() > 0) {
            lastError = errors.toString();
        }
    }

    private void startListener(String name, boolean enabled, StringJoiner errors, ListenerStart start) {
        if (!enabled) {
            log.info("{} disabled", name);
            return;
        }
        try {
            start.run();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            String message = ex.getMessage();
            if (message == null || message.isBlank()) {
                message = ex.getClass().getSimpleName();
            }
            log.error("Failed to start {}", name, ex);
            errors.add(name + ": " + message);
        }
    }

    @FunctionalInterface
    private interface ListenerStart {
        void run() throws Exception;
    }

    public boolean isHttpRunning() {
        return httpServer.isRunning();
    }

    public boolean isHttpsRunning() {
        return httpsServer.isRunning();
    }

    public boolean isSocksRunning() {
        return socksProxyServer.isRunning();
    }

    public boolean isWebProxyRunning() {
        return webProxy.isRunning();
    }

    public boolean isSshRunning() {
        return sshProxyServer.isRunning();
    }

    @PreDestroy
    public synchronized void shutdown() {
        webProxy.stop();
        httpServer.stop();
        httpsServer.stop();
        socksProxyServer.stop();
        sshProxyServer.stop();
        dnsRuntime.stop();
        tcpRuntime.stop();
        siteRuntime.stop();
        tunnelRelayRuntime.stop();
        tunnelClientRuntime.stop();
        metrics.resetActiveConnections();
    }
}
