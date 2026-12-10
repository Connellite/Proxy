package io.github.connellite.proxy.service;

import io.github.connellite.proxy.dto.AppSettings;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TunnelIdentityService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SettingsService settingsService;

    public AppSettings ensureStation(AppSettings settings) {
        boolean missingUuid = StringUtils.isBlank(settings.getTunnelStationUuid());
        boolean missingPassword = StringUtils.isBlank(settings.getTunnelStationPassword());
        if (!missingUuid && !missingPassword) {
            return settings;
        }
        if (missingUuid) {
            settings.setTunnelStationUuid(UUID.randomUUID().toString());
        }
        if (missingPassword) {
            byte[] bytes = new byte[16];
            RANDOM.nextBytes(bytes);
            settings.setTunnelStationPassword(Base64.getEncoder().withoutPadding().encodeToString(bytes));
        }
        return settingsService.save(settings);
    }
}
