package io.github.connellite.proxy.service;

import io.github.connellite.proxy.directory.AdDirectoryService;
import io.github.connellite.proxy.dto.AdUserRecord;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.Role;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import io.github.connellite.proxy.repository.RoleRepository;
import io.github.connellite.proxy.repository.SshUserKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProxyAuthServiceGssapiTest {

    private static final String PRINCIPAL = "alice@CORP.EXAMPLE";
    private static final String USER_SID = "S-1-5-21-1-2-3-1104";
    private static final String GROUP_SID = "S-1-5-21-1-2-3-1201";
    private static final AdUserRecord AD_ALICE =
            new AdUserRecord("CN=Alice,DC=corp,DC=example", "alice", USER_SID, Set.of(GROUP_SID));

    private final AppSettings settings = new AppSettings();
    private final ProxyUserRepository users = mock(ProxyUserRepository.class);
    private final SshUserKeyRepository keys = mock(SshUserKeyRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final SettingsService settingsService = mock(SettingsService.class);
    private final TrafficStatsService trafficStats = mock(TrafficStatsService.class);
    private final AdDirectoryService directory = mock(AdDirectoryService.class);
    private final ProxyGroupService groups = mock(ProxyGroupService.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private ProxyAuthService authService;

    @BeforeEach
    void setUp() {
        settings.setSshAuthMode("MIX");
        when(settingsService.get()).thenReturn(settings);
        when(trafficStats.isOverTrafficLimit(any(), anyLong())).thenReturn(false);
        when(encoder.encode(anyString())).thenReturn("random-hash");
        when(roles.findById(Role.USER)).thenReturn(Optional.of(userRole()));
        when(roles.findById(Role.ADMIN)).thenReturn(Optional.of(role(Role.ADMIN)));
        when(users.findByExternalNameIgnoreCase(USER_SID)).thenReturn(Optional.empty());
        when(users.save(any(ProxyUser.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(directory.resolveUser(PRINCIPAL)).thenReturn(Optional.of(
                new AdUserRecord("CN=Alice,DC=corp,DC=example", "alice", USER_SID, Set.of(GROUP_SID))));
        when(groups.hasSshAccess(Set.of(GROUP_SID))).thenReturn(true);
        authService = new ProxyAuthService(users, keys, encoder, settingsService, trafficStats, directory, groups, roles);
    }

    @Test
    void createsDomainAccountOnFirstLogin() {
        Optional<AuthenticatedSession> session = authService.authenticateGssapi("Alice", PRINCIPAL);

        assertThat(session).isPresent();
        assertThat(session.get().userId()).isEqualTo("alice");
        assertThat(session.get().groupExternalNames()).containsExactly(GROUP_SID);
        ArgumentCaptor<ProxyUser> saved = ArgumentCaptor.forClass(ProxyUser.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getExternalName()).isEqualTo(USER_SID);
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("random-hash");
        assertThat(saved.getValue().isSshPasswordEnabled()).isFalse();
        assertThat(saved.getValue().hasUserRole()).isTrue();
        assertThat(saved.getValue().hasAdminRole()).isFalse();
    }

    @Test
    void uiOnlyGroupCreatesAdminWithoutProxyAccess() {
        when(groups.hasSshAccess(Set.of(GROUP_SID))).thenReturn(false);
        when(groups.hasUiAccess(Set.of(GROUP_SID))).thenReturn(true);

        Optional<ProxyUser> account = authService.domainAccount(
                new AdUserRecord("CN=Alice,DC=corp,DC=example", "alice", USER_SID, Set.of(GROUP_SID)));

        assertThat(account).isPresent();
        assertThat(account.get().hasAdminRole()).isTrue();
        assertThat(account.get().hasUserRole()).isFalse();
    }

    @Test
    void linkedAccountRolesFollowGroups() {
        ProxyUser linked = domainUser("alice");
        when(users.findByExternalNameIgnoreCase(USER_SID)).thenReturn(Optional.of(linked));
        when(groups.hasSshAccess(Set.of(GROUP_SID))).thenReturn(false);
        when(groups.hasUiAccess(Set.of(GROUP_SID))).thenReturn(true);

        ProxyUser account = authService.domainAccount(
                new AdUserRecord("CN=Alice,DC=corp,DC=example", "alice", USER_SID, Set.of(GROUP_SID))).orElseThrow();

        assertThat(account.hasAdminRole()).isTrue();
        assertThat(account.hasUserRole()).isFalse();
        verify(users).save(linked);
    }

    @Test
    void reusesLinkedAccount() {
        ProxyUser linked = domainUser("alice.old");
        when(users.findByExternalNameIgnoreCase(USER_SID)).thenReturn(Optional.of(linked));

        Optional<AuthenticatedSession> session = authService.authenticateGssapi("alice", PRINCIPAL);

        assertThat(session).isPresent();
        assertThat(session.get().userId()).isEqualTo("alice.old");
        verify(users, never()).save(any());
    }

    @Test
    void rejectsSshUserOtherThanAdUser() {
        assertThat(authService.authenticateGssapi("bob", PRINCIPAL)).isEmpty();
        verify(users, never()).save(any());
    }

    @Test
    void rejectsUserWithoutSshGroup() {
        when(groups.hasSshAccess(Set.of(GROUP_SID))).thenReturn(false);

        assertThat(authService.authenticateGssapi("alice", PRINCIPAL)).isEmpty();
        verify(users, never()).save(any());
    }

    @Test
    void neverLinksLocalAccountWithSameName() {
        when(users.existsByIdIgnoreCase("alice")).thenReturn(true);

        assertThat(authService.authenticateGssapi("alice", PRINCIPAL)).isEmpty();
        verify(users, never()).save(any());
    }

    @Test
    void rejectedInLocalMode() {
        settings.setSshAuthMode("LOCAL");

        assertThat(authService.authenticateGssapi("alice", PRINCIPAL)).isEmpty();
        verify(directory, never()).resolveUser(any());
    }

    @Test
    void directoryFailureRejects() {
        when(directory.resolveUser(PRINCIPAL)).thenThrow(new IllegalStateException("LDAP down"));

        assertThat(authService.authenticateGssapi("alice", PRINCIPAL)).isEmpty();
    }

    @Test
    void domainAccountIgnoresLocalPasswordAndPublicKey() throws Exception {
        ProxyUser domain = domainUser("alice");
        domain.setSshPasswordEnabled(true);
        domain.setPasswordHash("hash");
        when(users.findByIdIgnoreCase("alice")).thenReturn(Optional.of(domain));
        when(encoder.matches("secret", "hash")).thenReturn(true);
        PublicKey key = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();

        assertThat(authService.authenticateSshPassword("alice", "secret")).isEmpty();
        assertThat(authService.authenticatePublicKey("alice", key)).isEmpty();
        verify(keys, never()).findByUser_IdAndFingerprint(any(), any());
        verify(encoder, never()).matches(any(), any());
    }

    @Test
    void domainSshPasswordIsCheckedInAd() {
        ProxyUser domain = domainUser("alice");
        when(users.findByIdIgnoreCase("alice")).thenReturn(Optional.of(domain));
        when(users.findByExternalNameIgnoreCase(USER_SID)).thenReturn(Optional.of(domain));
        when(directory.resolveFormLogin("alice")).thenReturn(Optional.of(AD_ALICE));
        when(directory.checkPassword(AD_ALICE, "ad-secret")).thenReturn(true);

        Optional<AuthenticatedSession> session = authService.authenticateSshPassword("alice", "ad-secret");

        assertThat(session).isPresent();
        assertThat(session.get().userId()).isEqualTo("alice");
        assertThat(session.get().groupExternalNames()).containsExactly(GROUP_SID);
    }

    @Test
    void firstSshPasswordLoginCreatesDomainAccount() {
        when(directory.resolveFormLogin("alice")).thenReturn(Optional.of(AD_ALICE));
        when(directory.checkPassword(AD_ALICE, "ad-secret")).thenReturn(true);

        assertThat(authService.authenticateSshPassword("alice", "ad-secret")).isPresent();
        verify(users).save(any(ProxyUser.class));
    }

    @Test
    void wrongAdPasswordIsRejected() {
        when(directory.resolveFormLogin("alice")).thenReturn(Optional.of(AD_ALICE));
        when(directory.checkPassword(AD_ALICE, "nope")).thenReturn(false);

        assertThat(authService.authenticateSshPassword("alice", "nope")).isEmpty();
        verify(users, never()).save(any());
    }

    @Test
    void adOnlyModeAcceptsAdPasswordAndRejectsLocalPassword() {
        settings.setSshAuthMode("AD");
        when(directory.resolveFormLogin("alice")).thenReturn(Optional.of(AD_ALICE));
        when(directory.checkPassword(AD_ALICE, "ad-secret")).thenReturn(true);
        ProxyUser local = new ProxyUser();
        local.setId("bob");
        local.setSshPasswordEnabled(true);
        local.setPasswordHash("hash");
        local.setRoles(new HashSet<>(Set.of(userRole())));
        when(users.findByIdIgnoreCase("bob")).thenReturn(Optional.of(local));
        when(encoder.matches("secret", "hash")).thenReturn(true);

        assertThat(authService.authenticateSshPassword("alice", "ad-secret")).isPresent();
        assertThat(authService.authenticateSshPassword("bob", "secret")).isEmpty();
        verify(encoder, never()).matches(any(), any());
    }

    @Test
    void domainSshPasswordRejectedInLocalMode() {
        settings.setSshAuthMode("LOCAL");
        when(users.findByIdIgnoreCase("alice")).thenReturn(Optional.of(domainUser("alice")));

        assertThat(authService.authenticateSshPassword("alice", "ad-secret")).isEmpty();
        verify(directory, never()).resolveFormLogin(any());
    }

    private static ProxyUser domainUser(String id) {
        ProxyUser user = new ProxyUser();
        user.setId(id);
        user.setExternalName(USER_SID);
        user.setRoles(new HashSet<>(Set.of(userRole())));
        return user;
    }

    private static Role userRole() {
        return role(Role.USER);
    }

    private static Role role(String id) {
        Role role = new Role();
        role.setId(id);
        role.setActive(true);
        return role;
    }
}
