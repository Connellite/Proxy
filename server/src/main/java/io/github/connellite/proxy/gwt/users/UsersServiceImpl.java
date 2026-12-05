package io.github.connellite.proxy.gwt.users;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.DirectorySettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAccessGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshIssuedKeyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshUserKeyRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserConnectionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UsersPageGWTDTO;
import io.github.connellite.proxy.client.rpc.users.UsersService;
import io.github.connellite.proxy.directory.AdDirectoryService;
import io.github.connellite.proxy.dto.AdGroupRecord;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.DirectoryStatus;
import io.github.connellite.proxy.dto.IssuedSshKey;
import io.github.connellite.proxy.dto.UserThroughput;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.mapper.DirectorySettingsMapper;
import io.github.connellite.proxy.mapper.ProxyGroupMapper;
import io.github.connellite.proxy.mapper.ProxyUserFormMapper;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.SshUserKey;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.service.ProxyGroupService;
import io.github.connellite.proxy.service.ProxyUserService;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.service.SshUserKeyService;
import io.github.connellite.proxy.service.TrafficStatsService;
import io.github.connellite.proxy.service.UserConnectionLog;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.time.DurationFormatUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class UsersServiceImpl extends GwtRemoteServiceServlet implements UsersService {

    private final ProxyUserService userService;
    private final SshUserKeyService sshUserKeyService;
    private final SettingsService settingsService;
    private final ProxyServerManager proxyServerManager;
    private final TrafficStatsService trafficStatsService;
    private final ProxyUserFormMapper proxyUserFormMapper;
    private final AdDirectoryService adDirectoryService;
    private final ProxyGroupService proxyGroupService;
    private final DirectorySettingsMapper directorySettingsMapper;
    private final ProxyGroupMapper proxyGroupMapper;
    private final UserConnectionLog userConnectionLog;
    private final AdminRpcSupport rpc;

    @Override
    public UsersPageGWTDTO getUsers() {
        UsersPageGWTDTO page = new UsersPageGWTDTO();
        page.setUsers(new ArrayList<>());
        for (ProxyUser user : userService.findAll()) {
            UserThroughput speed = trafficStatsService.throughputFor(user.getId());
            UserRowGWTDTO row = new UserRowGWTDTO();
            row.setId(user.getId());
            row.setExternalName(user.getExternalName());
            row.setEnabled(user.isEnabled());
            row.setExpired(user.isExpired());
            row.setRoleAdmin(user.hasAdminRole());
            row.setRoleUser(user.hasUserRole());
            row.setBootstrapAdmin(userService.isBootstrapAdmin(user.getId()));
            row.setMaxConnections(user.getMaxConnections());
            row.setTrafficLimitBytes(user.getTrafficLimitBytes());
            row.setSpeedLimitUpBps(user.getSpeedLimitUpBps());
            row.setSpeedLimitDownBps(user.getSpeedLimitDownBps());
            boolean overQuota = trafficStatsService.isOverTrafficLimit(user.getId(), user.getTrafficLimitBytes());
            row.setTrafficLimitExceeded(overQuota);
            row.setUsable(user.isUsable() && !overQuota && user.hasUserRole());
            row.setExpiresAt(rpc.formatInstant(user.getExpiresAt()));
            row.setBytesUp(user.getBytesUp());
            row.setBytesDown(user.getBytesDown());
            row.setActiveConnections(userService.activeConnections(user.getId()));
            row.setUpBps(speed.upBytesPerSec());
            row.setDownBps(speed.downBytesPerSec());
            row.setLastUsedAt(rpc.formatInstant(user.getLastUsedAt()));
            page.getUsers().add(row);
        }
        return page;
    }

    @Override
    public UserFormGWTDTO getUserForm(String id) {
        UserFormGWTDTO form = new UserFormGWTDTO();
        if (id == null) {
            form.setCreating(true);
            form.setEnabled(true);
            form.setRoleAdmin(false);
            form.setRoleUser(true);
            form.setBootstrapAdmin(false);
            form.setMaxConnections(0);
            form.setTrafficLimitBytes(-1);
            form.setSpeedLimitUpBps(-1);
            form.setSpeedLimitDownBps(-1);
            return form;
        }
        ProxyUser user = userService.getRequired(id);
        form.setCreating(false);
        form.setId(user.getId());
        form.setExternalName(user.getExternalName());
        form.setEnabled(user.isEnabled());
        form.setLocked(user.isLocked() || user.isAutomaticallyLocked());
        form.setRoleAdmin(user.hasAdminRole());
        form.setRoleUser(user.hasUserRole());
        form.setBootstrapAdmin(userService.isBootstrapAdmin(user.getId()));
        form.setMaxConnections(user.getMaxConnections());
        form.setTrafficLimitBytes(user.getTrafficLimitBytes());
        form.setSpeedLimitUpBps(user.getSpeedLimitUpBps());
        form.setSpeedLimitDownBps(user.getSpeedLimitDownBps());
        if (user.getExpiresAt() != null) {
            form.setExpiresAt(rpc.formatDate(user.getExpiresAt()));
        }
        return form;
    }

    @Override
    public void createUser(UserFormGWTDTO form) throws AdminRpcException {
        try {
            userService.create(proxyUserFormMapper.toForm(form));
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to create user", ex);
        }
    }

    @Override
    public void updateUser(UserFormGWTDTO form) throws AdminRpcException {
        if (form.getId() == null) {
            throw new AdminRpcException("User id is required");
        }
        try {
            userService.update(form.getId(), proxyUserFormMapper.toForm(form));
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to update user", ex);
        }
    }

    @Override
    public void setUserEnabled(String id, boolean enabled) {
        userService.setEnabled(id, enabled);
    }

    @Override
    public void resetUserTraffic(String id) {
        userService.resetTraffic(id);
    }

    @Override
    public void deleteUser(String id) throws AdminRpcException {
        try {
            userService.delete(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete user", ex);
        }
    }

    @Override
    public SshAccessGWTDTO getSshAccess(String userId) throws AdminRpcException {
        try {
            ProxyUser user = userService.getRequired(userId);
            SshAccessGWTDTO dto = new SshAccessGWTDTO();
            dto.setUserId(user.getId());
            dto.setSshPasswordEnabled(user.isSshPasswordEnabled());
            for (SshUserKey key : sshUserKeyService.list(user.getId())) {
                SshUserKeyRowGWTDTO row = new SshUserKeyRowGWTDTO();
                row.setId(key.getId());
                row.setComment(key.getComment());
                row.setFingerprint(key.getFingerprint());
                row.setCreatedAt(rpc.formatInstant(key.getCreatedAt()));
                dto.getKeys().add(row);
            }
            return dto;
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to load SSH access", ex);
        }
    }

    @Override
    public void setSshPasswordEnabled(String userId, boolean enabled) throws AdminRpcException {
        try {
            userService.setSshPasswordEnabled(userId, enabled);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to update SSH password", ex);
        }
    }

    @Override
    public SshIssuedKeyGWTDTO issueSshKey(String userId, String comment, String passphrase) throws AdminRpcException {
        try {
            IssuedSshKey issued = sshUserKeyService.issue(userId, comment, passphrase);
            SshIssuedKeyGWTDTO dto = new SshIssuedKeyGWTDTO();
            dto.setId(issued.id());
            dto.setFingerprint(issued.fingerprint());
            dto.setPublicKey(issued.publicKey());
            dto.setPrivateKey(issued.privateKey());
            dto.setEncrypted(issued.encrypted());
            return dto;
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to issue SSH key", ex);
        }
    }

    @Override
    public void revokeSshKey(String userId, long keyId) throws AdminRpcException {
        try {
            sshUserKeyService.revoke(userId, keyId);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to revoke SSH key", ex);
        }
    }

    @Override
    public DirectorySettingsGWTDTO getDirectorySettings() {
        AppSettings settings = settingsService.get();
        DirectorySettingsGWTDTO dto = directorySettingsMapper.toGWTDTO(settings);
        dto.setStatus(toStatusGWTDTO(adDirectoryService.status(settings)));
        dto.setGroups(new ArrayList<>(proxyGroupMapper.toRows(proxyGroupService.findAll())));
        return dto;
    }

    @Override
    public void saveDirectorySettings(DirectorySettingsGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = settingsService.get();
            directorySettingsMapper.apply(settings, form);
            settingsService.save(settings);
            proxyServerManager.restart();
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save directory settings", ex);
        }
    }

    @Override
    public DirectoryStatusGWTDTO testDirectoryConnection(DirectorySettingsGWTDTO form) throws AdminRpcException {
        try {
            AppSettings candidate = settingsService.get();
            directorySettingsMapper.apply(candidate, form);
            return toStatusGWTDTO(adDirectoryService.test(candidate));
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to test directory connection", ex);
        }
    }

    @Override
    public List<ProxyGroupRowGWTDTO> getProxyGroups() {
        return new ArrayList<>(proxyGroupMapper.toRows(proxyGroupService.findAll()));
    }

    @Override
    public void setProxyGroupAccess(long id, boolean sshAccess, boolean uiAccess) throws AdminRpcException {
        try {
            proxyGroupService.setAccess(id, sshAccess, uiAccess);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to update group", ex);
        }
    }

    @Override
    public void removeProxyGroup(long id) throws AdminRpcException {
        try {
            proxyGroupService.remove(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to remove group", ex);
        }
    }

    @Override
    public List<ProxyGroupRowGWTDTO> listAdGroups() throws AdminRpcException {
        try {
            Set<String> imported = proxyGroupService.importedExternalNames();
            List<ProxyGroupRowGWTDTO> rows = new ArrayList<>();
            for (AdGroupRecord group : adDirectoryService.listGroups()) {
                ProxyGroupRowGWTDTO row = new ProxyGroupRowGWTDTO();
                row.setName(group.name());
                row.setExternalName(group.externalName());
                row.setImported(imported.contains(group.externalName().toUpperCase(Locale.ROOT)));
                rows.add(row);
            }
            return rows;
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to list AD groups", ex);
        }
    }

    @Override
    public int importAdGroups(List<ProxyGroupRowGWTDTO> groups) throws AdminRpcException {
        try {
            List<AdGroupRecord> requested = new ArrayList<>();
            if (groups != null) {
                for (ProxyGroupRowGWTDTO row : groups) {
                    requested.add(new AdGroupRecord(null, row.getName(), row.getExternalName()));
                }
            }
            return proxyGroupService.importGroups(requested);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to import AD groups", ex);
        }
    }

    @Override
    public List<UserConnectionRowGWTDTO> getUserConnectionLog() {
        List<UserConnectionRowGWTDTO> rows = new ArrayList<>();
        for (UserConnectionLog.Entry entry : userConnectionLog.recent()) {
            UserConnectionRowGWTDTO row = new UserConnectionRowGWTDTO();
            row.setTime(rpc.formatQueryTime(entry.at()));
            row.setUser(entry.user());
            row.setProtocol(entry.protocol());
            row.setClient(entry.client());
            row.setBytesUp(entry.bytesUp());
            row.setBytesDown(entry.bytesDown());
            row.setOutcome(entry.outcome());
            row.setElapsed(DurationFormatUtils.formatDurationHMS(entry.millis()));
            rows.add(row);
        }
        return rows;
    }

    private DirectoryStatusGWTDTO toStatusGWTDTO(DirectoryStatus status) {
        DirectoryStatusGWTDTO dto = new DirectoryStatusGWTDTO();
        dto.setKeytabReadable(status.keytabReadable());
        dto.setKeytabMessage(status.keytabMessage());
        dto.setDomain(status.domain());
        dto.setLastLdapError(status.lastLdapError());
        dto.setLastLdapErrorAt(rpc.formatInstant(status.lastLdapErrorAt()));
        dto.setLastLdapSuccessAt(rpc.formatInstant(status.lastLdapSuccessAt()));
        return dto;
    }
}
