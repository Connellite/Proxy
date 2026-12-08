package io.github.connellite.proxy.service;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.tunnel.TunnelToken;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TunnelIdentityService {

    private final SettingsService settingsService;

    public AppSettings ensureToken(AppSettings settings) {
        if (StringUtils.isNotBlank(settings.getTunnelRelayToken())) {
            return settings;
        }
        settings.setTunnelRelayToken(TunnelToken.generate());
        return settingsService.save(settings);
    }

    public AppSettings ensureStation(AppSettings settings) {
        if (StringUtils.isNotBlank(settings.getTunnelStationUuid())) {
            return settings;
        }
        settings.setTunnelStationUuid(UUID.randomUUID().toString());
        return settingsService.save(settings);
    }
}
