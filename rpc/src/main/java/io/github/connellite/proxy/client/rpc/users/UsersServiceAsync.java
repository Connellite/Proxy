package io.github.connellite.proxy.client.rpc.users;

import com.google.gwt.user.client.rpc.AsyncCallback;
import io.github.connellite.proxy.client.rpc.dto.DirectorySettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAccessGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshIssuedKeyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserConnectionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UsersPageGWTDTO;

import java.util.List;

public interface UsersServiceAsync {

    void getUsers(AsyncCallback<UsersPageGWTDTO> callback);

    void getUserForm(String id, AsyncCallback<UserFormGWTDTO> callback);

    void createUser(UserFormGWTDTO form, AsyncCallback<Void> callback);

    void updateUser(UserFormGWTDTO form, AsyncCallback<Void> callback);

    void setUserEnabled(String id, boolean enabled, AsyncCallback<Void> callback);

    void resetUserTraffic(String id, AsyncCallback<Void> callback);

    void deleteUser(String id, AsyncCallback<Void> callback);

    void getSshAccess(String userId, AsyncCallback<SshAccessGWTDTO> callback);

    void setSshPasswordEnabled(String userId, boolean enabled, AsyncCallback<Void> callback);

    void issueSshKey(String userId, String comment, String passphrase, AsyncCallback<SshIssuedKeyGWTDTO> callback);

    void revokeSshKey(String userId, long keyId, AsyncCallback<Void> callback);

    void getDirectorySettings(AsyncCallback<DirectorySettingsGWTDTO> callback);

    void saveDirectorySettings(DirectorySettingsGWTDTO form, AsyncCallback<Void> callback);

    void testDirectoryConnection(DirectorySettingsGWTDTO form, AsyncCallback<DirectoryStatusGWTDTO> callback);

    void getProxyGroups(AsyncCallback<List<ProxyGroupRowGWTDTO>> callback);

    void setProxyGroupAccess(long id, boolean sshAccess, boolean uiAccess, AsyncCallback<Void> callback);

    void removeProxyGroup(long id, AsyncCallback<Void> callback);

    void listAdGroups(AsyncCallback<List<ProxyGroupRowGWTDTO>> callback);

    void importAdGroups(List<ProxyGroupRowGWTDTO> groups, AsyncCallback<Integer> callback);

    void getUserConnectionLog(AsyncCallback<List<UserConnectionRowGWTDTO>> callback);
}
