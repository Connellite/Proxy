package io.github.connellite.proxy.service;

import io.github.connellite.proxy.directory.AdDirectoryService;
import io.github.connellite.proxy.dto.AdUserRecord;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.Role;
import io.github.connellite.proxy.model.SshUserKey;
import io.github.connellite.proxy.proxy.ssh.SshAuthMode;
import io.github.connellite.proxy.proxy.ssh.SshKeyMaterial;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import io.github.connellite.proxy.repository.RoleRepository;
import io.github.connellite.proxy.repository.SshUserKeyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.PublicKey;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProxyAuthService {

    private static final int MAX_USER_ID_LENGTH = 64;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ProxyUserRepository userRepository;
    private final SshUserKeyRepository sshUserKeyRepository;
    private final PasswordEncoder passwordEncoder;
    private final SettingsService settingsService;
    private final TrafficStatsService trafficStatsService;
    private final AdDirectoryService directoryService;
    private final ProxyGroupService groupService;
    private final RoleRepository roleRepository;
    private final ConcurrentHashMap<String, UserConnectionState> connectionStates = new ConcurrentHashMap<>();

    public boolean isHttpAuthRequired() {
        return settingsService.get().isHttpAuthRequired();
    }

    public boolean isHttpsAuthRequired() {
        return settingsService.get().isHttpsAuthRequired();
    }

    public boolean isSocksAuthRequired() {
        return settingsService.get().isSocksAuthRequired();
    }

    public boolean isSocksUdpEnabled() {
        return settingsService.get().isSocksUdpEnabled();
    }

    public Optional<AuthenticatedSession> authenticateWebProxy(String username, String password) {
        if (StringUtils.isBlank(username) || StringUtils.isEmpty(password)) {
            return Optional.empty();
        }
        Optional<ProxyUser> account = usableProxyUser(username.trim());
        if (account.isEmpty()) {
            return Optional.empty();
        }
        ProxyUser user = account.get();
        if (!user.isDomainAccount()) {
            return passwordEncoder.matches(password, user.getPasswordHash())
                    ? Optional.of(new AuthenticatedSession(user)) : Optional.empty();
        }
        return directoryService.resolveFormLogin(user.getId())
                .filter(ad -> ad.externalName().equalsIgnoreCase(user.getExternalName()))
                .filter(ad -> directoryService.checkPassword(ad, password))
                .flatMap(ad -> domainAccount(ad).filter(ProxyUser::hasUserRole)
                        .map(current -> new AuthenticatedSession(current, ad.groupExternalNames())));
    }

    @Transactional(readOnly = true)
    public Optional<AuthenticatedSession> authenticate(String username, String password) {
        if (password == null) {
            return Optional.empty();
        }
        Optional<ProxyUser> user = usableProxyUser(username);
        if (user.isEmpty() || user.get().isDomainAccount()) {
            return Optional.empty();
        }
        if (!passwordEncoder.matches(password, user.get().getPasswordHash())) {
            return Optional.empty();
        }
        return Optional.of(new AuthenticatedSession(user.get()));
    }

    /**
     * SSH password auth. HTTP and SOCKS keep using {@link #authenticate} and ignore this flag.
     * <p>
     * Domain accounts, and names with no local account, go to AD when AD sign-in is on: the password is
     * checked by an LDAP bind, like a Linux host joined with SSSD. Not transactional: LDAP must not hold
     * a database connection.
     */
    public Optional<AuthenticatedSession> authenticateSshPassword(String username, String password) {
        String name = StringUtils.trimToNull(username);
        if (password == null || name == null) {
            return Optional.empty();
        }
        SshAuthMode mode = SshAuthMode.fromWire(settingsService.get().getSshAuthMode());
        Optional<ProxyUser> existing = userRepository.findByIdIgnoreCase(name);
        if (existing.isEmpty() || existing.get().isDomainAccount()) {
            if (mode.allowsDomain()) {
                return authenticateDomainSshPassword(name, password, existing.orElse(null));
            }
            if (existing.isPresent()) {
                log.info("SSH password auth rejected for '{}': domain account and AD sign-in is off", name);
                return Optional.empty();
            }
        } else if (!mode.allowsLocal()) {
            log.info("SSH password auth rejected for '{}': local account and SSH sign-in is AD only", name);
            return Optional.empty();
        }
        Optional<ProxyUser> user = usableProxyUser(name);
        if (user.isEmpty()) {
            log.info("SSH password auth rejected for '{}': unknown user, no active ROLE_USER, disabled, expired or over traffic limit", username);
            return Optional.empty();
        }
        if (!user.get().isSshPasswordEnabled()) {
            log.info("SSH password auth rejected for '{}': SSH password login is disabled for this user", username);
            return Optional.empty();
        }
        if (!passwordEncoder.matches(password, user.get().getPasswordHash())) {
            log.info("SSH password auth rejected for '{}': wrong password", username);
            return Optional.empty();
        }
        return Optional.of(new AuthenticatedSession(user.get()));
    }

    @Transactional(readOnly = true)
    public Optional<AuthenticatedSession> authenticatePublicKey(String username, PublicKey key) {
        if (key == null) {
            return Optional.empty();
        }
        Optional<ProxyUser> user = usableProxyUser(username);
        if (user.isEmpty()) {
            return Optional.empty();
        }
        if (user.get().isDomainAccount()) {
            log.info("SSH public key auth rejected for '{}': domain accounts", username);
            return Optional.empty();
        }
        String fingerprint;
        try {
            fingerprint = SshKeyMaterial.fingerprint(key);
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
        Optional<SshUserKey> stored = sshUserKeyRepository.findByUser_IdAndFingerprint(user.get().getId(), fingerprint);
        if (stored.isEmpty() || !SshKeyMaterial.matches(stored.get().getPublicKey(), key)) {
            return Optional.empty();
        }
        return Optional.of(new AuthenticatedSession(user.get()));
    }

    /**
     * SSH {@code gssapi-with-mic} after the Kerberos context and MIC are verified by SSHD.
     * Looks the principal up in AD, requires the SSH user name to equal the AD username attribute,
     * requires membership in an imported group with SSH access, then finds the account by objectSid
     * or creates it. Not transactional: LDAP must not hold a database connection.
     */
    public Optional<AuthenticatedSession> authenticateGssapi(String sshUsername, String principal) {
        if (!SshAuthMode.fromWire(settingsService.get().getSshAuthMode()).allowsDomain()) {
            log.info("SSH Kerberos auth rejected for '{}': AD sign-in is off", principal);
            return Optional.empty();
        }
        Optional<AdUserRecord> found;
        try {
            found = directoryService.resolveUser(principal);
        } catch (RuntimeException ex) {
            log.warn("SSH Kerberos auth rejected for '{}': directory lookup failed: {}", principal, ex.getMessage());
            return Optional.empty();
        }
        if (found.isEmpty()) {
            log.info("SSH Kerberos auth rejected for '{}': no matching AD user", principal);
            return Optional.empty();
        }
        AdUserRecord adUser = found.get();
        if (sshUsername == null || !adUser.username().equalsIgnoreCase(sshUsername.trim())) {
            log.info("SSH Kerberos auth rejected for '{}': SSH user '{}' is not AD user '{}'",
                    principal, sshUsername, adUser.username());
            return Optional.empty();
        }
        return domainSshSession(adUser, "SSH Kerberos auth", principal);
    }

    /**
     * AD password over SSH. The SSH user name must be the AD username attribute, as for Kerberos, and an
     * existing domain account must belong to the same objectSid.
     */
    private Optional<AuthenticatedSession> authenticateDomainSshPassword(String name, String password,
                                                                         ProxyUser existing) {
        AdUserRecord adUser;
        try {
            Optional<AdUserRecord> found = directoryService.resolveFormLogin(name);
            if (found.isEmpty() || !found.get().username().equalsIgnoreCase(name)) {
                log.info("SSH password auth rejected for '{}': unknown user (no local account, no matching AD user)",
                        name);
                return Optional.empty();
            }
            adUser = found.get();
            if (existing != null && !adUser.externalName().equalsIgnoreCase(existing.getExternalName())) {
                log.info("SSH password auth rejected for '{}': account is linked to {}, AD returned {}",
                        name, existing.getExternalName(), adUser.externalName());
                return Optional.empty();
            }
            if (!directoryService.checkPassword(adUser, password)) {
                log.info("SSH password auth rejected for '{}': wrong AD password", name);
                return Optional.empty();
            }
        } catch (RuntimeException ex) {
            log.warn("SSH password auth rejected for '{}': directory lookup failed: {}", name, ex.getMessage());
            return Optional.empty();
        }
        return domainSshSession(adUser, "SSH password auth", name);
    }

    /** Group check, account find-or-create with role sync, then the usual usability checks. */
    private Optional<AuthenticatedSession> domainSshSession(AdUserRecord adUser, String method, String who) {
        if (!groupService.hasSshAccess(adUser.groupExternalNames())) {
            log.info("{} rejected for '{}': not in an imported AD group with SSH access; user groups: {}",
                    method, who, adUser.describeGroups());
            return Optional.empty();
        }
        Optional<ProxyUser> account = domainAccount(adUser);
        if (account.isEmpty()) {
            return Optional.empty();
        }
        ProxyUser user = account.get();
        if (!user.hasUserRole()) {
            log.info("{} rejected for '{}': account '{}' has no active ROLE_USER", method, who, user.getId());
            return Optional.empty();
        }
        trafficStatsService.warmLiveTotal(user);
        if (!user.isUsable() || trafficStatsService.isOverTrafficLimit(user.getId(), user.getTrafficLimitBytes())) {
            log.info("{} rejected for '{}': account '{}' is disabled, expired or over traffic limit",
                    method, who, user.getId());
            return Optional.empty();
        }
        return Optional.of(new AuthenticatedSession(user, adUser.groupExternalNames()));
    }

    /**
     * Account linked to the AD objectSid, created on first login (SSH or admin UI). A local account that
     * already uses the AD user name is never linked, so an AD user cannot take it over.
     * <p>
     * Roles follow the imported groups on every login: SSH access gives {@code ROLE_USER},
     * UI access gives {@code ROLE_ADMIN}.
     */
    public Optional<ProxyUser> domainAccount(AdUserRecord adUser) {
        Optional<Set<Role>> roles = domainRoles(adUser);
        if (roles.isEmpty()) {
            return Optional.empty();
        }
        Optional<ProxyUser> linked = userRepository.findByExternalNameIgnoreCase(adUser.externalName());
        if (linked.isPresent()) {
            return Optional.of(syncRoles(linked.get(), roles.get()));
        }
        String id = adUser.username();
        if (id.length() > MAX_USER_ID_LENGTH) {
            log.warn("AD sign-in rejected: AD user name '{}' is longer than {} characters", id, MAX_USER_ID_LENGTH);
            return Optional.empty();
        }
        if (userRepository.existsByIdIgnoreCase(id)) {
            log.warn("AD sign-in rejected: local account '{}' exists and is not linked to AD user {}",
                    id, adUser.externalName());
            return Optional.empty();
        }
        ProxyUser user = new ProxyUser();
        user.setId(id);
        user.setExternalName(adUser.externalName());
        user.setPasswordHash(passwordEncoder.encode(randomSecret()));
        user.setSshPasswordEnabled(false);
        user.setRoles(roles.get());
        try {
            ProxyUser saved = userRepository.save(user);
            log.info("Created account '{}' for AD user {} with roles {}", saved.getId(), adUser.externalName(),
                    roleIds(roles.get()));
            return Optional.of(saved);
        } catch (DataIntegrityViolationException ex) {
            // A concurrent first login created it.
            return userRepository.findByExternalNameIgnoreCase(adUser.externalName())
                    .map(existing -> syncRoles(existing, roles.get()));
        }
    }

    private Optional<Set<Role>> domainRoles(AdUserRecord adUser) {
        Set<Role> roles = new HashSet<>();
        if (groupService.hasSshAccess(adUser.groupExternalNames())) {
            Optional<Role> role = roleRepository.findById(Role.USER);
            if (role.isEmpty()) {
                log.error("AD sign-in rejected: role {} is missing", Role.USER);
                return Optional.empty();
            }
            roles.add(role.get());
        }
        if (groupService.hasUiAccess(adUser.groupExternalNames())) {
            Optional<Role> role = roleRepository.findById(Role.ADMIN);
            if (role.isEmpty()) {
                log.error("AD sign-in rejected: role {} is missing", Role.ADMIN);
                return Optional.empty();
            }
            roles.add(role.get());
        }
        return Optional.of(roles);
    }

    private ProxyUser syncRoles(ProxyUser user, Set<Role> roles) {
        Set<String> current = roleIds(user.getRoles());
        Set<String> wanted = roleIds(roles);
        if (current.equals(wanted)) {
            return user;
        }
        user.setRoles(new HashSet<>(roles));
        ProxyUser saved = userRepository.save(user);
        log.info("Roles of AD account '{}' changed from {} to {}", saved.getId(), current, wanted);
        return saved;
    }

    private static Set<String> roleIds(Set<Role> roles) {
        Set<String> ids = new TreeSet<>();
        if (roles != null) {
            for (Role role : roles) {
                if (role != null && role.getId() != null) {
                    ids.add(role.getId());
                }
            }
        }
        return ids;
    }

    /** Never shown to anyone: domain accounts cannot sign in with a password. */
    private static String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private Optional<ProxyUser> usableProxyUser(String username) {
        if (StringUtils.isBlank(username)) {
            return Optional.empty();
        }
        Optional<ProxyUser> found = userRepository.findByIdIgnoreCase(username.trim());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        ProxyUser user = found.get();
        if (!user.hasUserRole()) {
            return Optional.empty();
        }
        trafficStatsService.warmLiveTotal(user);
        if (!user.isUsable() || trafficStatsService.isOverTrafficLimit(user.getId(), user.getTrafficLimitBytes())) {
            return Optional.empty();
        }
        return Optional.of(user);
    }

    public Optional<ConnectionPermit> acquireConnection(AuthenticatedSession session) {
        if (session == null) {
            return Optional.of(ConnectionPermit.NOOP);
        }
        ProxyUser user = userRepository.findById(session.userId()).orElse(null);
        if (user == null || !user.hasUserRole()) {
            return Optional.empty();
        }
        trafficStatsService.warmLiveTotal(user);
        if (!user.isUsable() || trafficStatsService.isOverTrafficLimit(user.getId(), user.getTrafficLimitBytes())) {
            return Optional.empty();
        }
        UserConnectionState state = connectionStates.computeIfAbsent(session.userId(), id -> new UserConnectionState());
        return state.tryAcquire(user.getMaxConnections());
    }

    public void releaseConnection(ConnectionPermit permit) {
        if (permit != null) {
            permit.release();
        }
    }

    public int activeConnectionsFor(String userId) {
        UserConnectionState state = connectionStates.get(userId);
        return state == null ? 0 : state.activeConnections();
    }

    public int totalActiveConnections() {
        return connectionStates.values().stream().mapToInt(UserConnectionState::activeConnections).sum();
    }

    public void clearActiveConnections() {
        connectionStates.clear();
    }

    public AppSettings currentSettings() {
        return settingsService.get();
    }

    public static final class ConnectionPermit {

        private static final ConnectionPermit NOOP = new ConnectionPermit(null, false);

        private final UserConnectionState state;
        private final boolean limited;
        private final AtomicBoolean released = new AtomicBoolean();

        private ConnectionPermit(UserConnectionState state, boolean limited) {
            this.state = state;
            this.limited = limited;
        }

        private void release() {
            if (state != null && released.compareAndSet(false, true)) {
                state.release(limited);
            }
        }
    }

    private static final class UserConnectionState {

        private final AtomicInteger activeConnections = new AtomicInteger();
        private Semaphore permits;
        private int maxConnections;

        synchronized Optional<ConnectionPermit> tryAcquire(int latestMaxConnections) {
            if (latestMaxConnections <= 0) {
                activeConnections.incrementAndGet();
                return Optional.of(new ConnectionPermit(this, false));
            }

            refreshPermits(latestMaxConnections);
            if (!permits.tryAcquire()) {
                return Optional.empty();
            }
            activeConnections.incrementAndGet();
            return Optional.of(new ConnectionPermit(this, true));
        }

        private void refreshPermits(int latestMaxConnections) {
            int active = activeConnections();
            if (active == 0 && (permits == null
                    || maxConnections != latestMaxConnections
                    || permits.availablePermits() != latestMaxConnections)) {
                permits = new Semaphore(latestMaxConnections);
                maxConnections = latestMaxConnections;
            } else if (permits == null) {
                permits = new Semaphore(Math.max(0, latestMaxConnections - active));
                maxConnections = latestMaxConnections;
            }
        }

        void release(boolean limited) {
            activeConnections.updateAndGet(value -> Math.max(0, value - 1));
            if (limited) {
                synchronized (this) {
                    if (permits != null) {
                        permits.release();
                    }
                }
            }
        }

        int activeConnections() {
            return Math.max(0, activeConnections.get());
        }
    }
}
