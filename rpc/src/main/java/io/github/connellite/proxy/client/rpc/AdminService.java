package io.github.connellite.proxy.client.rpc;

import com.google.gwt.user.client.rpc.RemoteService;
import com.google.gwt.user.client.rpc.RemoteServiceRelativePath;
import io.github.connellite.proxy.client.rpc.dto.DashboardDnsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardProxyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryListingGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectorySettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeadersPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.PasswordChangeGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayQueryRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayTcpSessionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SitesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAccessGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshIssuedKeyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxiesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserConnectionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UsersPageGWTDTO;

import java.util.List;

@RemoteServiceRelativePath("rpc/admin")
public interface AdminService extends RemoteService {

    DashboardProxyGWTDTO getDashboardProxy();

    DashboardDnsGWTDTO getDashboardDns();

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

    SftpPageGWTDTO getSftpAccess();

    /** Grants or changes SFTP access. A blank {@code path} turns SFTP off for the user. */
    void saveSftpAccess(String userId, String path, boolean readOnly) throws AdminRpcException;

    void removeSftpAccess(String userId) throws AdminRpcException;

    /** {@code null} path lists file system roots. */
    DirectoryListingGWTDTO listServerDirectories(String path) throws AdminRpcException;

    /** Creates a subfolder {@code name} in {@code parentPath}; returns its absolute path. */
    String createServerDirectory(String parentPath, String name) throws AdminRpcException;

    UpstreamProxiesPageGWTDTO getUpstreamProxies();

    UpstreamProxyFormGWTDTO getUpstreamProxyForm(Long id);

    void createUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException;

    void updateUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException;

    void deleteUpstreamProxy(long id);

    void selectUpstreamProxy(long id) throws AdminRpcException;

    void clearUpstreamProxySelection();

    /** Saves TTL and DPI tweaks for outbound sockets. Listeners keep running. */
    void saveOutboundSettings(OutboundSettingsGWTDTO form) throws AdminRpcException;

    HttpRequestHeadersPageGWTDTO getHttpRequestHeaders();

    void addHttpRequestHeader(String name, String value) throws AdminRpcException;

    void deleteHttpRequestHeader(long id) throws AdminRpcException;

    SettingsGWTDTO getSettings();

    void saveSettings(SettingsGWTDTO form) throws AdminRpcException;

    void restartProxy();

    void changePassword(PasswordChangeGWTDTO form) throws AdminRpcException;

    /** Saves admin-UI lockout only. Listeners keep running. */
    void saveAdminUiLockout(boolean enabled, int maxAttempts, int lockMinutes) throws AdminRpcException;

    EncryptionGWTDTO getEncryption();

    TlsStatusGWTDTO previewEncryption(EncryptionGWTDTO form) throws AdminRpcException;

    void saveEncryption(EncryptionGWTDTO form) throws AdminRpcException;

    /** Drops the stored ACME account location and key; the next order registers again. */
    void resetAcmeAccount() throws AdminRpcException;

    RelayPageGWTDTO getRelayPage();

    void saveRelaySettings(RelayPageGWTDTO form) throws AdminRpcException;

    void saveRelayRoute(RelayRouteRowGWTDTO row) throws AdminRpcException;

    void deleteRelayRoute(long id) throws AdminRpcException;

    void saveRelayDnsAllow(String cidr) throws AdminRpcException;

    void deleteRelayDnsAllow(long id) throws AdminRpcException;

    void saveRelayDohAllow(String cidr) throws AdminRpcException;

    void deleteRelayDohAllow(long id) throws AdminRpcException;

    void saveRelayDoh3Allow(String cidr) throws AdminRpcException;

    void deleteRelayDoh3Allow(long id) throws AdminRpcException;

    void saveRelayDotAllow(String cidr) throws AdminRpcException;

    void deleteRelayDotAllow(long id) throws AdminRpcException;

    void saveRelayDoqAllow(String cidr) throws AdminRpcException;

    void deleteRelayDoqAllow(long id) throws AdminRpcException;

    void saveRelayTcpAllow(String cidr) throws AdminRpcException;

    void deleteRelayTcpAllow(long id) throws AdminRpcException;

    SitesPageGWTDTO getSitesPage();

    /** Saves the site listener and restarts it. Reads enabled, bind host and port. */
    void saveSiteSettings(SitesPageGWTDTO form) throws AdminRpcException;

    /** Route, certificate, networks and headers in one save. An ACME site is ordered afterwards. */
    void saveSite(SiteRowGWTDTO form) throws AdminRpcException;

    void deleteSite(long id) throws AdminRpcException;

    /** Orders the site's ACME certificate now, even when the current one is still good. */
    void orderSiteCertificate(long id) throws AdminRpcException;

    void saveProxyAllow(String cidr) throws AdminRpcException;

    void deleteProxyAllow(long id) throws AdminRpcException;

    List<RelayQueryRowGWTDTO> getRelayQueryLog();

    List<RelayTcpSessionRowGWTDTO> getRelayTcpSessionLog();

    List<UserConnectionRowGWTDTO> getUserConnectionLog();
}
