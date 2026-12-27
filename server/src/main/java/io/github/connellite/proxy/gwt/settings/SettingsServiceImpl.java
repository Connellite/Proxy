package io.github.connellite.proxy.gwt.settings;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.PasswordChangeGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.settings.SettingsService;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.mapper.AdminRpcManualMapper;
import io.github.connellite.proxy.mapper.AppSettingsMapper;
import io.github.connellite.proxy.mapper.PasswordChangeFormMapper;
import io.github.connellite.proxy.model.ProxyAllow;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.service.AdminUiLockoutService;
import io.github.connellite.proxy.service.ProxyAllowService;
import io.github.connellite.proxy.service.ProxyUserService;
import lombok.RequiredArgsConstructor;
import io.github.connellite.proxy.webproxy.WebProxyTls;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SettingsServiceImpl extends GwtRemoteServiceServlet implements SettingsService {

    private final io.github.connellite.proxy.service.SettingsService settingsService;
    private final AdminUiLockoutService adminUiLockoutService;
    private final ProxyServerManager proxyServerManager;
    private final ProxyUserService userService;
    private final PasswordChangeFormMapper passwordChangeFormMapper;
    private final AppSettingsMapper appSettingsMapper;
    private final AdminRpcManualMapper adminRpcManualMapper;
    private final ProxyAllowService proxyAllowService;
    private final AdminRpcSupport rpc;

    @Override
    public SettingsGWTDTO getSettings() {
        SettingsGWTDTO dto = adminRpcManualMapper.toSettingsGWTDTO(settingsService.get());
        for (ProxyAllow allow : proxyAllowService.allows()) {
            dto.getProxyAllows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
        }
        return dto;
    }

    @Override
    public void saveSettings(SettingsGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = settingsService.get();
            appSettingsMapper.apply(settings, form);
            if (StringUtils.isNotBlank(form.getWebProxyPrivateKey())) {
                settings.setWebProxyPrivateKey(form.getWebProxyPrivateKey().trim());
            }
            if (settings.isWebProxyEnabled()) {
                WebProxyTls.create(settings);
            }
            settingsService.save(settings);
            proxyServerManager.restart();
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save settings", ex);
        }
    }

    @Override
    public void restartProxy() {
        proxyServerManager.restart();
    }

    @Override
    public void changePassword(PasswordChangeGWTDTO form) throws AdminRpcException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new AdminRpcException("Not authenticated");
        }
        try {
            userService.changePassword(auth.getName(), passwordChangeFormMapper.toForm(form));
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to change password", ex);
        }
    }

    @Override
    public void saveAdminUiLockout(boolean enabled, int maxAttempts, int lockMinutes) throws AdminRpcException {
        try {
            adminUiLockoutService.updatePolicy(enabled, maxAttempts, lockMinutes);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save admin UI lockout", ex);
        }
    }

    @Override
    public void saveProxyAllow(String cidr) throws AdminRpcException {
        try {
            proxyAllowService.save(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save proxy allowlist entry", ex);
        }
    }

    @Override
    public void deleteProxyAllow(long id) throws AdminRpcException {
        try {
            proxyAllowService.delete(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete proxy allowlist entry", ex);
        }
    }
}
