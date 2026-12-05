package io.github.connellite.proxy.client.rpc;

import com.google.gwt.user.client.rpc.AsyncCallback;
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
import io.github.connellite.proxy.client.rpc.dto.UserConnectionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SitesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAccessGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshIssuedKeyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxiesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UsersPageGWTDTO;

import java.util.List;

public interface AdminServiceAsync {

    void getDashboardProxy(AsyncCallback<DashboardProxyGWTDTO> callback);

    void getDashboardDns(AsyncCallback<DashboardDnsGWTDTO> callback);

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

    void getSftpAccess(AsyncCallback<SftpPageGWTDTO> callback);

    void saveSftpAccess(String userId, String path, boolean readOnly, AsyncCallback<Void> callback);

    void removeSftpAccess(String userId, AsyncCallback<Void> callback);

    void listServerDirectories(String path, AsyncCallback<DirectoryListingGWTDTO> callback);

    void createServerDirectory(String parentPath, String name, AsyncCallback<String> callback);

    void getUpstreamProxies(AsyncCallback<UpstreamProxiesPageGWTDTO> callback);

    void getUpstreamProxyForm(Long id, AsyncCallback<UpstreamProxyFormGWTDTO> callback);

    void createUpstreamProxy(UpstreamProxyFormGWTDTO form, AsyncCallback<Void> callback);

    void updateUpstreamProxy(UpstreamProxyFormGWTDTO form, AsyncCallback<Void> callback);

    void deleteUpstreamProxy(long id, AsyncCallback<Void> callback);

    void selectUpstreamProxy(long id, AsyncCallback<Void> callback);

    void clearUpstreamProxySelection(AsyncCallback<Void> callback);

    void saveOutboundSettings(OutboundSettingsGWTDTO form, AsyncCallback<Void> callback);

    void getHttpRequestHeaders(AsyncCallback<HttpRequestHeadersPageGWTDTO> callback);

    void addHttpRequestHeader(String name, String value, AsyncCallback<Void> callback);

    void deleteHttpRequestHeader(long id, AsyncCallback<Void> callback);

    void getSettings(AsyncCallback<SettingsGWTDTO> callback);

    void saveSettings(SettingsGWTDTO form, AsyncCallback<Void> callback);

    void restartProxy(AsyncCallback<Void> callback);

    void changePassword(PasswordChangeGWTDTO form, AsyncCallback<Void> callback);

    void saveAdminUiLockout(boolean enabled, int maxAttempts, int lockMinutes, AsyncCallback<Void> callback);

    void getEncryption(AsyncCallback<EncryptionGWTDTO> callback);

    void previewEncryption(EncryptionGWTDTO form, AsyncCallback<TlsStatusGWTDTO> callback);

    void saveEncryption(EncryptionGWTDTO form, AsyncCallback<Void> callback);

    void resetAcmeAccount(AsyncCallback<Void> callback);

    void getRelayPage(AsyncCallback<RelayPageGWTDTO> callback);

    void saveRelaySettings(RelayPageGWTDTO form, AsyncCallback<Void> callback);

    void saveRelayRoute(RelayRouteRowGWTDTO row, AsyncCallback<Void> callback);

    void deleteRelayRoute(long id, AsyncCallback<Void> callback);

    void saveRelayDnsAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDnsAllow(long id, AsyncCallback<Void> callback);

    void saveRelayDohAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDohAllow(long id, AsyncCallback<Void> callback);

    void saveRelayDoh3Allow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDoh3Allow(long id, AsyncCallback<Void> callback);

    void saveRelayDotAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDotAllow(long id, AsyncCallback<Void> callback);

    void saveRelayDoqAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayDoqAllow(long id, AsyncCallback<Void> callback);

    void saveRelayTcpAllow(String cidr, AsyncCallback<Void> callback);

    void deleteRelayTcpAllow(long id, AsyncCallback<Void> callback);

    void getSitesPage(AsyncCallback<SitesPageGWTDTO> callback);

    void saveSiteSettings(SitesPageGWTDTO form, AsyncCallback<Void> callback);

    void saveSite(SiteRowGWTDTO form, AsyncCallback<Void> callback);

    void deleteSite(long id, AsyncCallback<Void> callback);

    void orderSiteCertificate(long id, AsyncCallback<Void> callback);

    void saveProxyAllow(String cidr, AsyncCallback<Void> callback);

    void deleteProxyAllow(long id, AsyncCallback<Void> callback);

    void getRelayQueryLog(AsyncCallback<List<RelayQueryRowGWTDTO>> callback);

    void getRelayTcpSessionLog(AsyncCallback<List<RelayTcpSessionRowGWTDTO>> callback);

    void getUserConnectionLog(AsyncCallback<List<UserConnectionRowGWTDTO>> callback);
}
