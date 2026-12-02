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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsChecker;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Admin UI form login for AD users: the password is checked by an LDAP bind as the user, and access
 * requires live membership in an imported group with UI access. The account is found by objectSid or
 * created like on the first Kerberos SSH login. {@code ROLE_ADMIN} is granted to the session only, so
 * removing the user from the group takes effect on the next sign-in.
 * <p>
 * Returns null (local provider decides) when no group has UI access, LDAP is not set up, or the name
 * belongs to a local account. Runs before the local provider. Not a bean, so the global authentication
 * manager does not pick it up and a wrong password costs one AD bind, not two.
 */
@Slf4j
@RequiredArgsConstructor
public class AdAdminAuthenticationProvider implements AuthenticationProvider {

    private static final String BAD_CREDENTIALS = "Bad credentials";

    private final SettingsService settingsService;
    private final ProxyUserRepository userRepository;
    private final AdDirectoryService directoryService;
    private final ProxyGroupService groupService;
    private final ProxyAuthService authService;
    private final UserDetailsChecker statusChecker = new AccountStatusUserDetailsChecker();

    @Override
    public Authentication authenticate(Authentication authentication) {
        String username = StringUtils.trimToNull(authentication.getName());
        AppSettings settings = settingsService.get();
        if (username == null || StringUtils.isAnyBlank(settings.getLdapUrl(), settings.getLdapBaseDn())
                || !groupService.anyUiAccess()) {
            return null;
        }
        Optional<ProxyUser> local = userRepository.findByIdIgnoreCase(username);
        if (local.isPresent() && !local.get().isDomainAccount()) {
            return null;
        }
        Object credentials = authentication.getCredentials();
        String password = credentials == null ? "" : credentials.toString();

        AdUserRecord adUser;
        try {
            Optional<AdUserRecord> found = directoryService.resolveFormLogin(username);
            if (found.isEmpty()) {
                if (local.isEmpty()) {
                    return null;
                }
                log.info("Admin UI sign-in rejected for '{}': no matching AD user", username);
                throw new BadCredentialsException(BAD_CREDENTIALS);
            }
            adUser = found.get();
            if (!directoryService.checkPassword(adUser, password)) {
                log.info("Admin UI sign-in rejected for '{}': wrong AD password", username);
                throw new BadCredentialsException(BAD_CREDENTIALS);
            }
        } catch (IllegalStateException ex) {
            log.warn("Admin UI sign-in rejected for '{}': directory unavailable: {}", username, ex.getMessage());
            throw new InternalAuthenticationServiceException("Directory unavailable", ex);
        }

        if (!groupService.hasUiAccess(adUser.groupExternalNames())) {
            log.info("Admin UI sign-in rejected for '{}': not in an imported AD group with UI access; user groups: {}",
                    username, adUser.describeGroups());
            throw new BadCredentialsException(BAD_CREDENTIALS);
        }
        ProxyUser user = authService.domainAccount(adUser)
                .orElseThrow(() -> new BadCredentialsException(BAD_CREDENTIALS));
        if (!settings.isAdminUiLockoutEnabled()) {
            user.setIgnoreAutomaticLock(true);
        }
        statusChecker.check(user);

        List<GrantedAuthority> authorities = new ArrayList<>(user.getAuthorities());
        if (!user.hasAdminRole()) {
            authorities.add(new SimpleGrantedAuthority(Role.ADMIN));
        }
        log.info("Admin UI sign-in via AD for '{}' ({})", user.getId(), adUser.externalName());
        return new UsernamePasswordAuthenticationToken(user, null, authorities);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
