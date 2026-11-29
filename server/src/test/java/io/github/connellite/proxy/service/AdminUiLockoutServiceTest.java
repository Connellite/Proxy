package io.github.connellite.proxy.service;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.Role;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminUiLockoutServiceTest {

    private ProxyUser admin;
    private ProxyUserRepository repository;
    private SettingsService settingsService;
    private AppSettings settings;
    private AdminUiLockoutService lockout;

    @BeforeEach
    void setUp() {
        admin = user("admin", Role.ADMIN);
        repository = mock(ProxyUserRepository.class);
        when(repository.findByIdIgnoreCase("admin")).thenReturn(Optional.of(admin));
        when(repository.findByIdIgnoreCase("missing")).thenReturn(Optional.empty());
        when(repository.save(any(ProxyUser.class))).thenAnswer(invocation -> invocation.getArgument(0));
        settingsService = mock(SettingsService.class);
        settings = new AppSettings();
        settings.setAdminUiLockoutEnabled(true);
        settings.setAdminUiLockoutMaxAttempts(5);
        settings.setAdminUiLockoutMinutes(15);
        when(settingsService.get()).thenReturn(settings);
        lockout = new AdminUiLockoutService(repository, settingsService);
    }

    @Test
    void locksOnTheConfiguredAttemptAndClearsAfterSuccess() {
        for (int attempt = 1; attempt < 5; attempt++) {
            assertThat(lockout.recordFailure("admin")).isFalse();
            assertThat(admin.getUiFailedLogins()).isEqualTo(attempt);
            assertThat(admin.getUiLockedUntil()).isNull();
        }

        assertThat(lockout.recordFailure("admin")).isTrue();
        assertThat(admin.getUiFailedLogins()).isEqualTo(5);
        Instant lockedUntil = admin.getUiLockedUntil();
        assertThat(lockedUntil).isAfter(Instant.now().plus(14, ChronoUnit.MINUTES));
        assertThat(lockedUntil).isBefore(Instant.now().plus(16, ChronoUnit.MINUTES));

        assertThat(lockout.recordFailure("admin")).isTrue();
        assertThat(admin.getUiFailedLogins()).isEqualTo(5);
        assertThat(admin.getUiLockedUntil()).isEqualTo(lockedUntil);

        admin.setLocked(true);
        lockout.recordSuccess("admin");
        assertThat(admin.getUiFailedLogins()).isZero();
        assertThat(admin.getUiLockedUntil()).isNull();
        assertThat(admin.isLocked()).isTrue();
    }

    @Test
    void expiredLockStartsAFreshCount() {
        admin.setUiFailedLogins(5);
        admin.setUiLockedUntil(Instant.now().minusSeconds(5));

        assertThat(lockout.recordFailure("admin")).isFalse();

        assertThat(admin.getUiFailedLogins()).isEqualTo(1);
        assertThat(admin.getUiLockedUntil()).isNull();
        assertThat(admin.isAccountNonLocked()).isTrue();
    }

    @Test
    void ignoresUnknownDisabledAndNonAdminUsers() {
        ProxyUser proxyOnly = user("proxy", Role.USER);
        ProxyUser disabled = user("disabled", Role.ADMIN);
        disabled.setEnabled(false);
        when(repository.findByIdIgnoreCase("proxy")).thenReturn(Optional.of(proxyOnly));
        when(repository.findByIdIgnoreCase("disabled")).thenReturn(Optional.of(disabled));

        assertThat(lockout.recordFailure("missing")).isFalse();
        assertThat(lockout.recordFailure("proxy")).isFalse();
        assertThat(lockout.recordFailure("disabled")).isFalse();
        assertThat(lockout.recordFailure("  ")).isFalse();

        verify(repository, never()).save(any());
    }

    @Test
    void disabledPolicyDoesNotCountOrEnforceATemporaryLock() {
        settings.setAdminUiLockoutEnabled(false);
        admin.setUiFailedLogins(4);
        admin.setUiLockedUntil(Instant.now().plusSeconds(60));

        assertThat(lockout.recordFailure("admin")).isFalse();
        assertThat(admin.getUiFailedLogins()).isEqualTo(4);
        lockout.recordSuccess("admin");
        assertThat(admin.getUiLockedUntil()).isAfter(Instant.now());
        verify(repository, never()).save(any());

        AdminUserDetailsService details = new AdminUserDetailsService(repository, settingsService);
        UserDetails loaded = details.loadUserByUsername("admin");
        assertThat(loaded.isAccountNonLocked()).isTrue();

        admin.setLocked(true);
        assertThat(details.loadUserByUsername("admin").isAccountNonLocked()).isFalse();
    }

    @Test
    void rejectsPolicyOutsideTheAllowedRange() {
        assertThatThrownBy(() -> lockout.updatePolicy(true, 0, 15))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> lockout.updatePolicy(true, 21, 15))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> lockout.updatePolicy(true, 5, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> lockout.updatePolicy(true, 5, 1441))
                .isInstanceOf(IllegalArgumentException.class);
        verify(settingsService, never()).save(any());

        lockout.updatePolicy(false, 3, 10);
        assertThat(settings.isAdminUiLockoutEnabled()).isFalse();
        assertThat(settings.getAdminUiLockoutMaxAttempts()).isEqualTo(3);
        assertThat(settings.getAdminUiLockoutMinutes()).isEqualTo(10);
        verify(settingsService).save(settings);
    }

    private static ProxyUser user(String id, String roleId) {
        ProxyUser user = new ProxyUser();
        user.setId(id);
        user.setEnabled(true);
        Role role = new Role();
        role.setId(roleId);
        role.setActive(true);
        user.setRoles(Set.of(role));
        return user;
    }
}
