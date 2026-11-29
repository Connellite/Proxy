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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * Counts wrong admin-UI passwords and stores a temporary lock. Proxy authentication does not use this.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUiLockoutService {

    private static final DateTimeFormatter LOCK_UNTIL_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssX").withZone(ZoneId.systemDefault());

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
            log.info("Admin UI sign-in rejected for '{}': wrong password", user.getId());
            return false;
        }
        if (user.isAutomaticallyLocked()) {
            logLocked(user);
            return true;
        }
        if (user.getUiLockedUntil() != null) {
            user.setUiLockedUntil(null);
            user.setUiFailedLogins(0);
        }
        int attempts = user.getUiFailedLogins() + 1;
        int maxAttempts = settings.getAdminUiLockoutMaxAttempts();
        user.setUiFailedLogins(attempts);
        log.info("Admin UI sign-in rejected for '{}': wrong password, attempt {} of {}",
                user.getId(), attempts, maxAttempts);
        if (attempts >= maxAttempts) {
            user.setUiLockedUntil(Instant.now().plus(settings.getAdminUiLockoutMinutes(), ChronoUnit.MINUTES));
            userRepository.save(user);
            logLocked(user);
            return true;
        }
        userRepository.save(user);
        return false;
    }

    @Transactional(readOnly = true)
    public void logLocked(String username) {
        ProxyUser user = find(username);
        if (user == null) {
            log.info("Admin UI sign-in rejected for '{}': locked", username);
            return;
        }
        logLocked(user);
    }

    @Transactional(readOnly = true)
    public void logExpired(String username) {
        ProxyUser user = find(username);
        log.info("Admin UI sign-in rejected for '{}': expired", user == null ? username : user.getId());
    }

    @Transactional
    public void recordSuccess(String username) {
        ProxyUser user = adminUser(username);
        log.info("Admin UI sign-in succeeded for '{}'", user == null ? username : user.getId());
        if (user == null || !settingsService.get().isAdminUiLockoutEnabled()) {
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

    private void logLocked(ProxyUser user) {
        if (user.isAutomaticallyLocked()) {
            String until = user.getUiLockedUntil() == null ? "null" : LOCK_UNTIL_FMT.format(user.getUiLockedUntil());
            log.info("Admin UI sign-in rejected for '{}': locked until {}", user.getId(), until);
            return;
        }
        log.info("Admin UI sign-in rejected for '{}': locked", user.getId());
    }

    private ProxyUser adminUser(String username) {
        ProxyUser user = find(username);
        if (user == null || !user.isEnabled() || !user.hasAdminRole()) {
            return null;
        }
        return user;
    }

    private ProxyUser find(String username) {
        String name = StringUtils.trimToNull(username);
        if (name == null) {
            return null;
        }
        return userRepository.findByIdIgnoreCase(name).orElse(null);
    }
}
