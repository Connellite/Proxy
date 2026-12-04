package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserDetailsService implements UserDetailsService {

    private final ProxyUserRepository userRepository;
    private final SettingsService settingsService;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String name = StringUtils.trimToNull(username);
        if (name == null) {
            log.info("Admin UI sign-in rejected for '{}': user not found", username);
            throw new UsernameNotFoundException("User not found");
        }
        ProxyUser user = userRepository.findByIdIgnoreCase(name).orElse(null);
        if (user == null || !user.hasAdminRole()) {
            log.info("Admin UI sign-in rejected for '{}': user not found", name);
            throw new UsernameNotFoundException("User not found");
        }
        if (user.isDomainAccount()) {
            log.info("Admin UI sign-in rejected for '{}': domain accounts sign in with the AD password", user.getId());
            throw new UsernameNotFoundException("User not found");
        }
        if (!user.isEnabled()) {
            log.info("Admin UI sign-in rejected for '{}': disabled", user.getId());
            throw new UsernameNotFoundException("User not found");
        }
        if (!settingsService.get().isAdminUiLockoutEnabled()) {
            user.setIgnoreAutomaticLock(true);
        }
        return user;
    }
}
