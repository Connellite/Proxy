package io.github.connellite.proxy.client.rpc.settings;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.PasswordChangeGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;

public interface SettingsServiceAsync {

    void getSettings(AsyncCallback<SettingsGWTDTO> callback);

    void saveSettings(SettingsGWTDTO form, AsyncCallback<Void> callback);

    void restartProxy(AsyncCallback<Void> callback);

    void changePassword(PasswordChangeGWTDTO form, AsyncCallback<Void> callback);

    void saveAdminUiLockout(boolean enabled, int maxAttempts, int lockMinutes, AsyncCallback<Void> callback);

    void saveProxyAllow(String cidr, AsyncCallback<Void> callback);

    void deleteProxyAllow(long id, AsyncCallback<Void> callback);
}
