package io.github.connellite.proxy.security;

import io.github.connellite.proxy.directory.AdDirectoryService;
import io.github.connellite.proxy.dto.AdUserRecord;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.Role;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import io.github.connellite.proxy.service.ProxyAuthService;
import io.github.connellite.proxy.service.ProxyGroupService;
import io.github.connellite.proxy.service.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdAdminAuthenticationProviderTest {

    private static final String USER_SID = "S-1-5-21-1-2-3-1104";
    private static final String GROUP_SID = "S-1-5-21-1-2-3-1301";
    private static final AdUserRecord AD_ALICE =
            new AdUserRecord("CN=Alice,DC=corp,DC=example", "alice", USER_SID, Set.of(GROUP_SID));

    private final AppSettings settings = new AppSettings();
    private final SettingsService settingsService = mock(SettingsService.class);
    private final ProxyUserRepository users = mock(ProxyUserRepository.class);
    private final AdDirectoryService directory = mock(AdDirectoryService.class);
    private final ProxyGroupService groups = mock(ProxyGroupService.class);
    private final ProxyAuthService authService = mock(ProxyAuthService.class);
    private AdAdminAuthenticationProvider provider;

    @BeforeEach
    void setUp() {
        settings.setLdapUrl("ldap://dc1.corp.example");
        settings.setLdapBaseDn("DC=corp,DC=example");
        when(settingsService.get()).thenReturn(settings);
        when(groups.anyUiAccess()).thenReturn(true);
        when(groups.hasUiAccess(Set.of(GROUP_SID))).thenReturn(true);
        when(users.findByIdIgnoreCase(any())).thenReturn(Optional.empty());
        when(directory.resolveFormLogin("alice")).thenReturn(Optional.of(AD_ALICE));
        when(directory.checkPassword(AD_ALICE, "secret")).thenReturn(true);
        when(authService.domainAccount(AD_ALICE)).thenReturn(Optional.of(domainUser()));
        provider = new AdAdminAuthenticationProvider(settingsService, users, directory, groups, authService);
    }

    @Test
    void signsInWithSyncedAdminRole() {
        Authentication result = provider.authenticate(login("alice", "secret"));

        assertThat(result).isNotNull();
        assertThat(result.getName()).isEqualTo("alice");
        assertThat(result.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly(Role.ADMIN);
    }

    @Test
    void accountWithoutAdminRoleIsRejected() {
        ProxyUser proxyOnly = domainUser(Role.USER);
        when(authService.domainAccount(AD_ALICE)).thenReturn(Optional.of(proxyOnly));

        assertThatThrownBy(() -> provider.authenticate(login("alice", "secret")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void wrongPasswordIsRejected() {
        assertThatThrownBy(() -> provider.authenticate(login("alice", "nope")))
                .isInstanceOf(BadCredentialsException.class);
        verify(authService, never()).domainAccount(any());
    }

    @Test
    void userOutsideUiGroupIsRejected() {
        when(groups.hasUiAccess(Set.of(GROUP_SID))).thenReturn(false);

        assertThatThrownBy(() -> provider.authenticate(login("alice", "secret")))
                .isInstanceOf(BadCredentialsException.class);
        verify(authService, never()).domainAccount(any());
    }

    @Test
    void localAccountIsLeftToLocalProvider() {
        ProxyUser local = new ProxyUser();
        local.setId("alice");
        when(users.findByIdIgnoreCase("alice")).thenReturn(Optional.of(local));

        assertThat(provider.authenticate(login("alice", "secret"))).isNull();
        verify(directory, never()).resolveFormLogin(any());
    }

    @Test
    void skippedWhenNoGroupHasUiAccess() {
        when(groups.anyUiAccess()).thenReturn(false);

        assertThat(provider.authenticate(login("alice", "secret"))).isNull();
        verify(directory, never()).resolveFormLogin(any());
    }

    @Test
    void unknownAdUserFallsThrough() {
        when(directory.resolveFormLogin("bob")).thenReturn(Optional.empty());

        assertThat(provider.authenticate(login("bob", "secret"))).isNull();
    }

    @Test
    void directoryOutageStopsSignIn() {
        when(directory.resolveFormLogin("alice")).thenThrow(new IllegalStateException("LDAP down"));

        assertThatThrownBy(() -> provider.authenticate(login("alice", "secret")))
                .isInstanceOf(InternalAuthenticationServiceException.class);
    }

    @Test
    void disabledDomainAccountIsRejected() {
        ProxyUser disabled = domainUser();
        disabled.setEnabled(false);
        when(authService.domainAccount(AD_ALICE)).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> provider.authenticate(login("alice", "secret")))
                .isInstanceOf(DisabledException.class);
    }

    private static UsernamePasswordAuthenticationToken login(String username, String password) {
        return new UsernamePasswordAuthenticationToken(username, password);
    }

    private static ProxyUser domainUser() {
        return domainUser(Role.ADMIN);
    }

    private static ProxyUser domainUser(String roleId) {
        ProxyUser user = new ProxyUser();
        user.setId("alice");
        user.setExternalName(USER_SID);
        Role role = new Role();
        role.setId(roleId);
        role.setActive(true);
        user.setRoles(new HashSet<>(Set.of(role)));
        return user;
    }
}
