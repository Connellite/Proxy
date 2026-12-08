package io.github.connellite.proxy.tunnel.relay;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.TunnelRelayToken;
import io.github.connellite.proxy.repository.TunnelRelayTokenRepository;
import io.github.connellite.proxy.service.TunnelAllowCatalog;
import io.github.connellite.proxy.service.TunnelStationService;
import io.github.connellite.proxy.tls.TlsService;
import io.netty.handler.ssl.SslContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class TunnelRelayRuntime {

    private final TlsService tlsService;
    private final TunnelAllowCatalog allowCatalog;
    private final TunnelRelayTokenRepository tokenRepository;
    private final TunnelStationService stationService;
    private final Object lock = new Object();
    private TunnelRelayHub hub;

    public void restart(AppSettings settings) {
        synchronized (lock) {
            stopUnlocked();
            if (settings == null || !settings.isTunnelRelayEnabled()) {
                log.info("SSH bridge relay disabled");
                return;
            }
            allowCatalog.reload();
            SslContext ssl;
            try {
                ssl = tlsService.serverContext(settings);
            } catch (Exception ex) {
                throw new IllegalStateException(ex.getMessage() == null
                        ? "Relay certificate is not configured" : ex.getMessage(), ex);
            }
            TunnelRelayHub next = new TunnelRelayHub(
                    ssl,
                    tokenValues(),
                    allowCatalog.networks(),
                    stationService);
            try {
                next.start(settings.getTunnelRelayBindHost(), settings.getTunnelRelayPort());
                hub = next;
            } catch (RuntimeException ex) {
                next.stop();
                throw ex;
            } catch (InterruptedException ex) {
                next.stop();
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Tunnel relay start was interrupted");
            }
        }
    }

    public void stop() {
        synchronized (lock) {
            stopUnlocked();
        }
    }

    private void stopUnlocked() {
        TunnelRelayHub current = hub;
        hub = null;
        if (current != null) {
            current.stop();
        }
    }

    public void refreshAllows() {
        allowCatalog.reload();
        TunnelRelayHub current = hub;
        if (current != null) {
            current.setAllows(allowCatalog.networks());
        }
    }

    public void refreshTokens() {
        TunnelRelayHub current = hub;
        if (current != null) {
            List<String> tokens = tokenValues();
            current.setTokens(tokens);
            log.info("SSH bridge relay tokens updated, count={}", tokens.size());
        }
    }

    public void removeToken(String token) {
        TunnelRelayHub current = hub;
        if (current != null) {
            current.removeToken(token);
            log.info("SSH bridge relay token removed");
        }
    }

    private List<String> tokenValues() {
        List<String> values = new ArrayList<>();
        for (TunnelRelayToken row : tokenRepository.findAll()) {
            if (row.getToken() != null && !row.getToken().isBlank()) {
                values.add(row.getToken());
            }
        }
        return values;
    }

    public Set<String> online() {
        TunnelRelayHub current = hub;
        return current == null ? Set.of() : current.online();
    }

    public boolean running() {
        return hub != null;
    }
}
