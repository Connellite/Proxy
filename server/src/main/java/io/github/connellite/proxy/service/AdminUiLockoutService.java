package io.github.connellite.proxy.service;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Counts wrong admin-UI passwords and stores a temporary lock. Proxy authentication does not use this.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUiLockoutService {

    public static final int MIN_ATTEMPTS = 1;
    public static final int MAX_ATTEMPTS = 20;
    public static final int MIN_MINUTES = 1;
    public static final int MAX_MINUTES = 1440;

    private final ProxyUserRepository userRepository;
    private final SettingsService settingsService;

    /**
     * @return true when this failure left the account temporarily locked
     */
    @Transactional
    public boolean recordFailure(String username) {
        ProxyUser user = adminUser(username);
        if (user == null) {
            return false;
        }
        AppSettings settings = settingsService.get();
        if (!settings.isAdminUiLockoutEnabled()) {
            return false;
        }
        if (user.isAutomaticallyLocked()) {
            return true;
        }
        if (user.getUiLockedUntil() != null) {
            user.setUiLockedUntil(null);
            user.setUiFailedLogins(0);
        }
        int attempts = user.getUiFailedLogins() + 1;
        user.setUiFailedLogins(attempts);
        if (attempts >= settings.getAdminUiLockoutMaxAttempts()) {
            user.setUiLockedUntil(Instant.now().plus(settings.getAdminUiLockoutMinutes(), ChronoUnit.MINUTES));
            userRepository.save(user);
            log.info("Admin UI locked for '{}' until {}", user.getId(), user.getUiLockedUntil());
            return true;
        }
        userRepository.save(user);
        return false;
    }

    @Transactional
    public void recordSuccess(String username) {
        if (!settingsService.get().isAdminUiLockoutEnabled()) {
            return;
        }
        ProxyUser user = adminUser(username);
        if (user == null) {
            return;
        }
        if (user.getUiFailedLogins() == 0 && user.getUiLockedUntil() == null) {
            return;
        }
        user.setUiFailedLogins(0);
        user.setUiLockedUntil(null);
        userRepository.save(user);
    }

    @Transactional
    public void updatePolicy(boolean enabled, int maxAttempts, int lockMinutes) {
        if (maxAttempts < MIN_ATTEMPTS || maxAttempts > MAX_ATTEMPTS) {
            throw new IllegalArgumentException(
                    "Admin UI lockout attempts must be between " + MIN_ATTEMPTS + " and " + MAX_ATTEMPTS);
        }
        if (lockMinutes < MIN_MINUTES || lockMinutes > MAX_MINUTES) {
            throw new IllegalArgumentException(
                    "Admin UI lockout minutes must be between " + MIN_MINUTES + " and " + MAX_MINUTES);
        }
        AppSettings settings = settingsService.get();
        settings.setAdminUiLockoutEnabled(enabled);
        settings.setAdminUiLockoutMaxAttempts(maxAttempts);
        settings.setAdminUiLockoutMinutes(lockMinutes);
        settingsService.save(settings);
    }

    private ProxyUser adminUser(String username) {
        String name = StringUtils.trimToNull(username);
        if (name == null) {
            return null;
        }
        ProxyUser user = userRepository.findByIdIgnoreCase(name).orElse(null);
        if (user == null || !user.isEnabled() || !user.hasAdminRole()) {
            return null;
        }
        return user;
    }
}
