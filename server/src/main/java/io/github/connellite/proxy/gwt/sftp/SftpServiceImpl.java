package io.github.connellite.proxy.gwt.sftp;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.SftpGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpUserRowGWTDTO;
import io.github.connellite.proxy.client.rpc.sftp.SftpService;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.model.ProxyGroup;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.SftpAccess;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.service.ProxyGroupService;
import io.github.connellite.proxy.service.ProxyUserService;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.service.SftpAccessService;
import io.github.connellite.proxy.service.TrafficStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class SftpServiceImpl extends GwtRemoteServiceServlet implements SftpService {

    private final ProxyGroupService groupService;
    private final ProxyUserService userService;
    private final SftpAccessService sftpAccessService;
    private final SettingsService settingsService;
    private final ProxyServerManager proxyServerManager;
    private final TrafficStatsService trafficStatsService;
    private final AdminRpcSupport rpc;

    @Override
    public SftpPageGWTDTO getSftpAccess() {
        AppSettings settings = settingsService.get();
        SftpPageGWTDTO page = new SftpPageGWTDTO();
        page.setSshEnabled(settings.isSshEnabled());
        page.setSshRunning(proxyServerManager.isSshRunning());
        page.setSshPort(settings.getSshPort());
        for (ProxyGroup group : groupService.findAll()) {
            SftpGroupRowGWTDTO row = new SftpGroupRowGWTDTO();
            row.setGroupId(group.getId());
            row.setName(group.getName());
            row.setSshAccess(group.isSshAccess());
            row.setRoot(group.getSftpRootPath());
            row.setReadOnly(group.isSftpReadOnly());
            row.setPriority(group.getSftpPriority());
            page.getGroups().add(row);
        }
        Map<String, SftpAccess> access = new HashMap<>();
        for (SftpAccess row : sftpAccessService.findAll()) {
            access.put(row.getUserId(), row);
        }
        for (ProxyUser user : userService.findAll()) {
            SftpUserRowGWTDTO row = new SftpUserRowGWTDTO();
            row.setUserId(user.getId());
            row.setDomainAccount(user.isDomainAccount());
            boolean overQuota = trafficStatsService.isOverTrafficLimit(user.getId(), user.getTrafficLimitBytes());
            row.setUsable(user.isUsable() && !overQuota && user.hasUserRole());
            SftpAccess granted = access.get(user.getId());
            row.setRoot(granted == null ? null : granted.getRootPath());
            row.setReadOnly(granted != null && granted.isReadOnly());
            page.getUsers().add(row);
        }
        return page;
    }

    @Override
    public void saveSftpAccess(String userId, String path, boolean readOnly) throws AdminRpcException {
        try {
            sftpAccessService.save(userId, path, readOnly);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save SFTP access", ex);
        }
    }

    @Override
    public void removeSftpAccess(String userId) throws AdminRpcException {
        try {
            sftpAccessService.remove(userId);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to remove SFTP access", ex);
        }
    }
    @Override
    public void saveGroupSftpAccess(long groupId, String path, boolean readOnly, int priority) throws AdminRpcException {
        try {
            sftpAccessService.saveGroup(groupId, path, readOnly, priority);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to update group SFTP access", ex);
        }
    }

    @Override
    public void removeGroupSftpAccess(long groupId) throws AdminRpcException {
        saveGroupSftpAccess(groupId, null, false, 0);
    }
}
