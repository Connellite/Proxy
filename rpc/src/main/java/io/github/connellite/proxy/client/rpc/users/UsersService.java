package io.github.connellite.proxy.client.rpc.users;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.DirectorySettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAccessGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshIssuedKeyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserConnectionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UsersPageGWTDTO;

import java.util.List;

@RemoteServiceRelativePath("rpc/users")
public interface UsersService extends RemoteService {

    UsersPageGWTDTO getUsers();

    UserFormGWTDTO getUserForm(String id);

    void createUser(UserFormGWTDTO form) throws AdminRpcException;

    void updateUser(UserFormGWTDTO form) throws AdminRpcException;

    void setUserEnabled(String id, boolean enabled);

    void resetUserTraffic(String id);

    void deleteUser(String id) throws AdminRpcException;

    SshAccessGWTDTO getSshAccess(String userId) throws AdminRpcException;

    void setSshPasswordEnabled(String userId, boolean enabled) throws AdminRpcException;

    SshIssuedKeyGWTDTO issueSshKey(String userId, String comment, String passphrase) throws AdminRpcException;

    void revokeSshKey(String userId, long keyId) throws AdminRpcException;

    DirectorySettingsGWTDTO getDirectorySettings();

    /** Saves SSH auth mode, Kerberos and LDAP settings and restarts the SSH listener. */
    void saveDirectorySettings(DirectorySettingsGWTDTO form) throws AdminRpcException;

    /** Checks the keytab and binds to LDAP with the given (unsaved) values. */
    DirectoryStatusGWTDTO testDirectoryConnection(DirectorySettingsGWTDTO form) throws AdminRpcException;

    List<ProxyGroupRowGWTDTO> getProxyGroups();

    void setProxyGroupAccess(long id, boolean sshAccess, boolean uiAccess) throws AdminRpcException;

    void removeProxyGroup(long id) throws AdminRpcException;

    /** Groups found in AD with the group filter, flagged when already imported. */
    List<ProxyGroupRowGWTDTO> listAdGroups() throws AdminRpcException;

    /** Imports the chosen AD groups; returns how many were added. */
    int importAdGroups(List<ProxyGroupRowGWTDTO> groups) throws AdminRpcException;

    List<UserConnectionRowGWTDTO> getUserConnectionLog();
}
