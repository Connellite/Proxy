package io.github.connellite.proxy.service;

import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.Role;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProxyAuthServiceTest {

    @Test
    void enforcesMaxConnectionsWithSemaphorePermits() {
        ProxyUser user = userWithMaxConnections("user-1", 2);
        ProxyAuthService authService = authServiceFor(user);
        AuthenticatedSession session = new AuthenticatedSession(user);

        ProxyAuthService.ConnectionPermit first = authService.acquireConnection(session).orElseThrow();
        ProxyAuthService.ConnectionPermit second = authService.acquireConnection(session).orElseThrow();

        assertThat(authService.acquireConnection(session)).isEmpty();
        assertThat(authService.activeConnectionsFor(user.getId())).isEqualTo(2);

        authService.releaseConnection(first);

        ProxyAuthService.ConnectionPermit third = authService.acquireConnection(session).orElseThrow();

        authService.releaseConnection(second);
        authService.releaseConnection(third);
    }

    @Test
    void restoresFullLimitedCapacityAfterUnlimitedConnectionsDrain() {
        ProxyUser user = userWithMaxConnections("user-1", 0);
        ProxyAuthService authService = authServiceFor(user);
        AuthenticatedSession session = new AuthenticatedSession(user);

        ProxyAuthService.ConnectionPermit unlimited = authService.acquireConnection(session).orElseThrow();

        user.setMaxConnections(2);
        ProxyAuthService.ConnectionPermit limited = authService.acquireConnection(session).orElseThrow();
        assertThat(authService.acquireConnection(session)).isEmpty();

        authService.releaseConnection(unlimited);
        authService.releaseConnection(limited);

        ProxyAuthService.ConnectionPermit first = authService.acquireConnection(session).orElseThrow();
        ProxyAuthService.ConnectionPermit second = authService.acquireConnection(session).orElseThrow();

        assertThat(authService.acquireConnection(session)).isEmpty();

        authService.releaseConnection(first);
        authService.releaseConnection(second);
    }

    @Test
    void uiLockDoesNotBlockProxyPassword() {
        ProxyUser user = userWithMaxConnections("ada", 0);
        user.setLocked(true);
        user.setUiLockedUntil(Instant.now().plusSeconds(600));
        user.setUiFailedLogins(5);
        user.setPasswordHash("hash");
        ProxyUserRepository repository = mock(ProxyUserRepository.class);
        when(repository.findByIdIgnoreCase("ada")).thenReturn(Optional.of(user));
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.matches("secret", "hash")).thenReturn(true);
        TrafficStatsService trafficStats = mock(TrafficStatsService.class);
        ProxyAuthService authService = new ProxyAuthService(repository, null, encoder, null, trafficStats,
                null, null, null);

        assertThat(authService.authenticate("ada", "secret")).isPresent();
    }

    private static ProxyAuthService authServiceFor(ProxyUser user) {
        ProxyUserRepository repository = mock(ProxyUserRepository.class);
        when(repository.findById(user.getId())).thenAnswer(invocation -> Optional.of(user));
        TrafficStatsService trafficStats = mock(TrafficStatsService.class);
        when(trafficStats.isOverTrafficLimit(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyLong())).thenReturn(false);
        return new ProxyAuthService(repository, null, null, null, trafficStats, null, null, null);
    }

    private static ProxyUser userWithMaxConnections(String id, int maxConnections) {
        ProxyUser user = new ProxyUser();
        user.setId(id);
        user.setEnabled(true);
        user.setMaxConnections(maxConnections);
        Role userRole = new Role();
        userRole.setId(Role.USER);
        userRole.setActive(true);
        Set<Role> roles = new HashSet<>();
        roles.add(userRole);
        user.setRoles(roles);
        return user;
    }
}
