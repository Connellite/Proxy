package io.github.connellite.proxy.client.rpc.settings;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.PasswordChangeGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;

@RemoteServiceRelativePath("rpc/settings")
public interface SettingsService extends RemoteService {

    SettingsGWTDTO getSettings();

    void saveSettings(SettingsGWTDTO form) throws AdminRpcException;

    void restartProxy();

    void changePassword(PasswordChangeGWTDTO form) throws AdminRpcException;

    /** Saves admin-UI lockout only. Listeners keep running. */
    void saveAdminUiLockout(boolean enabled, int maxAttempts, int lockMinutes) throws AdminRpcException;

    void saveProxyAllow(String cidr) throws AdminRpcException;

    void deleteProxyAllow(long id) throws AdminRpcException;
}
