package io.github.connellite.proxy.gwt;

#if SPRING_BOOT_3
import com.google.gwt.user.server.rpc.jakarta.RemoteServiceServlet;
import jakarta.servlet.http.HttpServletRequest;
#else
import com.google.gwt.user.server.rpc.RemoteServiceServlet;
import javax.servlet.http.HttpServletRequest;
#endif

import com.google.gwt.user.server.rpc.SerializationPolicy;
import com.google.gwt.user.server.rpc.SerializationPolicyLoader;
import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.AdminService;
import io.github.connellite.proxy.client.rpc.dto.DashboardDnsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardProxyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryListingGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectorySettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DirectoryStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.EncryptionGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeaderRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.HttpRequestHeadersPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.OutboundSettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.PasswordChangeGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.ProxyGroupRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayAllowRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayQueryRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteModeGWT;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayTcpSessionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SettingsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SftpUserRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteCertificateSourceGWT;
import io.github.connellite.proxy.client.rpc.dto.SiteHeaderRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SitesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshAccessGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshIssuedKeyGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SshUserKeyRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.TlsStatusGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxiesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UpstreamProxyTypeGWT;
import io.github.connellite.proxy.client.rpc.dto.UserConnectionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserFormGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UserRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.UsersPageGWTDTO;
import io.github.connellite.proxy.directory.AdDirectoryService;
import io.github.connellite.proxy.dto.AdGroupRecord;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.DirectoryListing;
import io.github.connellite.proxy.dto.DirectoryStatus;
import io.github.connellite.proxy.dto.IssuedSshKey;
import io.github.connellite.proxy.dto.SiteForm;
import io.github.connellite.proxy.dto.TlsStatus;
import io.github.connellite.proxy.dto.UserThroughput;
import io.github.connellite.proxy.mapper.AdminRpcManualMapper;
import io.github.connellite.proxy.mapper.AppSettingsMapper;
import io.github.connellite.proxy.mapper.DirectorySettingsMapper;
import io.github.connellite.proxy.mapper.PasswordChangeFormMapper;
import io.github.connellite.proxy.mapper.ProxyGroupMapper;
import io.github.connellite.proxy.mapper.ProxyUserFormMapper;
import io.github.connellite.proxy.mapper.TlsStatusMapper;
import io.github.connellite.proxy.mapper.UpstreamProxyFormMapper;
import io.github.connellite.proxy.model.HttpRequestHeader;
import io.github.connellite.proxy.model.SftpAccess;
import io.github.connellite.proxy.model.ProxyAllow;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.DnsAllow;
import io.github.connellite.proxy.model.Doh3Allow;
import io.github.connellite.proxy.model.DohAllow;
import io.github.connellite.proxy.model.DoqAllow;
import io.github.connellite.proxy.model.DotAllow;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.model.RelayRouteMode;
import io.github.connellite.proxy.model.RelayTcpAllow;
import io.github.connellite.proxy.model.SiteAllow;
import io.github.connellite.proxy.model.SiteCertificate;
import io.github.connellite.proxy.model.SiteCertificateSource;
import io.github.connellite.proxy.model.SiteHeader;
import io.github.connellite.proxy.model.SshUserKey;
import io.github.connellite.proxy.model.UpstreamProxy;
import io.github.connellite.proxy.model.UpstreamProxyType;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.tls.AcmeCertificateService;
import io.github.connellite.proxy.tls.SelfSignedCertificateService;
import io.github.connellite.proxy.tls.SelfSignedSubject;
import io.github.connellite.proxy.tls.TlsService;
import io.github.connellite.proxy.service.HttpRequestHeaderService;
import io.github.connellite.proxy.dns.DnsRelayRouteService;
import io.github.connellite.proxy.dns.relay.RelayAllowService;
import io.github.connellite.proxy.dns.server.DnsAllowService;
import io.github.connellite.proxy.util.HostPort;
import io.github.connellite.proxy.dns.upstream.UpstreamDnsEndpoint;
import io.github.connellite.proxy.dns.server.DnsServer;
import io.github.connellite.proxy.dns.server.Doh3Server;
import io.github.connellite.proxy.dns.server.DohServer;
import io.github.connellite.proxy.dns.server.DoqServer;
import io.github.connellite.proxy.dns.server.DotServer;
import io.github.connellite.proxy.dns.server.QueryLog;
import io.github.connellite.proxy.dns.relay.tcp.TcpServer;
import io.github.connellite.proxy.dns.relay.tcp.TcpSessionLog;
import io.github.connellite.proxy.service.AdminUiLockoutService;
import io.github.connellite.proxy.service.ProxyAllowService;
import io.github.connellite.proxy.service.ProxyGroupService;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.ProxyUserService;
import io.github.connellite.proxy.service.SftpAccessService;
import io.github.connellite.proxy.service.SshUserKeyService;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.service.TrafficStatsService;
import io.github.connellite.proxy.service.UpstreamProxyService;
import io.github.connellite.proxy.service.UserConnectionLog;
import io.github.connellite.proxy.site.SiteCatalog;
import io.github.connellite.proxy.site.SiteHeaders;
import io.github.connellite.proxy.site.SiteRuntime;
import io.github.connellite.proxy.site.SiteService;
import io.github.connellite.proxy.util.LocalBindAddresses;
import io.github.connellite.proxy.util.ServerDirectoryUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.time.DurationFormatUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminServiceImpl extends RemoteServiceServlet implements AdminService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter QUERY_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ProxyUserService userService;
    private final SshUserKeyService sshUserKeyService;
    private final SftpAccessService sftpAccessService;
    private final UpstreamProxyService upstreamProxyService;
    private final HttpRequestHeaderService requestHeaderService;
    private final SettingsService settingsService;
    private final AdminUiLockoutService adminUiLockoutService;
    private final ProxyServerManager proxyServerManager;
    private final ProxyMetrics proxyMetrics;
    private final TrafficStatsService trafficStatsService;
    private final TlsService tlsService;
    private final AcmeCertificateService acmeCertificateService;
    private final SelfSignedCertificateService selfSignedCertificateService;
    private final ProxyUserFormMapper proxyUserFormMapper;
    private final PasswordChangeFormMapper passwordChangeFormMapper;
    private final UpstreamProxyFormMapper upstreamProxyFormMapper;
    private final AppSettingsMapper appSettingsMapper;
    private final TlsStatusMapper tlsStatusMapper;
    private final AdminRpcManualMapper adminRpcManualMapper;
    private final ZoneId appZoneId;
    private final DnsRelayRouteService dnsRelayRouteService;
    private final RelayAllowService relayAllowService;
    private final DnsAllowService dnsAllowService;
    private final ProxyAllowService proxyAllowService;
    private final QueryLog relayQueryLog;
    private final TcpSessionLog relayTcpSessionLog;
    private final UserConnectionLog userConnectionLog;
    private final DnsServer relayDnsServer;
    private final TcpServer relayTcpServer;
    private final DohServer relayDohServer;
    private final Doh3Server relayDoh3Server;
    private final DotServer relayDotServer;
    private final DoqServer relayDoqServer;
    private final AdDirectoryService adDirectoryService;
    private final ProxyGroupService proxyGroupService;
    private final DirectorySettingsMapper directorySettingsMapper;
    private final ProxyGroupMapper proxyGroupMapper;
    private final SiteService siteService;
    private final SiteCatalog siteCatalog;
    private final SiteRuntime siteRuntime;

    /**
     * Spring Boot serves {@code *.gwt.rpc} from the classpath ({@code static/proxyAdmin/}),
     * not via {@code ServletContext#getResource}, so load the policy explicitly.
     */
    @Override
    protected SerializationPolicy doGetSerializationPolicy(HttpServletRequest request,
                                                           String moduleBaseURL,
                                                           String strongName) {
        String resourcePath = "static/proxyAdmin/" + strongName + ".gwt.rpc";
        try (InputStream stream = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath)) {
            if (stream != null) {
                return SerializationPolicyLoader.loadFromStream(stream, null);
            }
        } catch (IOException | ParseException ex) {
            log.warn("Failed to load GWT serialization policy {}", resourcePath, ex);
        }
        SerializationPolicy fallback = super.doGetSerializationPolicy(request, moduleBaseURL, strongName);
        if (fallback == null) {
            log.warn("GWT serialization policy not found for strongName={} (looked for classpath:{})",
                    strongName, resourcePath);
        }
        return fallback;
    }

    @Override
    public DashboardProxyGWTDTO getDashboardProxy() {
        AppSettings settings = settingsService.get();
        List<ProxyUser> users = userService.findAll();
        DashboardProxyGWTDTO dto = new DashboardProxyGWTDTO();
        dto.setHttpRunning(proxyServerManager.isHttpRunning());
        dto.setHttpsRunning(proxyServerManager.isHttpsRunning());
        dto.setSocksRunning(proxyServerManager.isSocksRunning());
        dto.setSshRunning(proxyServerManager.isSshRunning());
        dto.setHttpBind(bindLabel(dto.isHttpRunning(), settings.getHttpBindHost(), settings.getHttpPort()));
        dto.setHttpsBind(bindLabel(dto.isHttpsRunning(), settings.getHttpsBindHost(), settings.getHttpsPort()));
        dto.setSocksBind(bindLabel(dto.isSocksRunning(), settings.getSocksBindHost(), settings.getSocksPort()));
        dto.setSshBind(bindLabel(dto.isSshRunning(), settings.getSshBindHost(), settings.getSshPort()));
        dto.setHttpPort(settings.getHttpPort());
        dto.setHttpsPort(settings.getHttpsPort());
        dto.setSocksPort(settings.getSocksPort());
        dto.setSshPort(settings.getSshPort());
        dto.setActiveConnections(proxyMetrics.getActiveConnections());
        dto.setUserCount(users.size());
        dto.setEnabledUsers((int) users.stream().filter(ProxyUser::isUsable).count());
        dto.setLastError(proxyServerManager.getLastError());
        dto.setTotalBytesUp(proxyMetrics.getBytesUpTotal());
        dto.setTotalBytesDown(proxyMetrics.getBytesDownTotal());
        dto.setSessionBytesUp(proxyMetrics.getBytesUpSession());
        dto.setSessionBytesDown(proxyMetrics.getBytesDownSession());
        return dto;
    }

    @Override
    public DashboardDnsGWTDTO getDashboardDns() {
        AppSettings settings = settingsService.get();
        List<RelayRoute> routes = dnsRelayRouteService.findAll();
        DashboardDnsGWTDTO dto = new DashboardDnsGWTDTO();
        dto.setDnsRunning(relayDnsServer.isRunning());
        dto.setTcpRunning(relayTcpServer.isRunning());
        dto.setDohRunning(relayDohServer.isRunning());
        dto.setDoh3Running(relayDoh3Server.isRunning());
        dto.setDotRunning(relayDotServer.isRunning());
        dto.setDoqRunning(relayDoqServer.isRunning());
        dto.setDnsBind(bindLabel(dto.isDnsRunning(), settings.getRelayDnsBindHost(), settings.getRelayDnsPort()));
        dto.setTcpBind(bindLabel(dto.isTcpRunning(), settings.getRelayTcpBindHost(), settings.getRelayTcpPort()));
        dto.setDohBind(bindLabel(dto.isDohRunning(), settings.getRelayDohBindHost(), settings.getRelayDohPort()));
        dto.setDoh3Bind(bindLabel(dto.isDoh3Running(), settings.getRelayDoh3BindHost(), settings.getRelayDoh3Port()));
        dto.setDotBind(bindLabel(dto.isDotRunning(), settings.getRelayDotBindHost(), settings.getRelayDotPort()));
        dto.setDoqBind(bindLabel(dto.isDoqRunning(), settings.getRelayDoqBindHost(), settings.getRelayDoqPort()));
        dto.setDnsPort(settings.getRelayDnsPort());
        dto.setTcpPort(settings.getRelayTcpPort());
        dto.setDohPort(settings.getRelayDohPort());
        dto.setDoh3Port(settings.getRelayDoh3Port());
        dto.setDotPort(settings.getRelayDotPort());
        dto.setDoqPort(settings.getRelayDoqPort());
        dto.setRouteCount(routes.size());
        dto.setEnabledRouteCount((int) routes.stream().filter(RelayRoute::isEnabled).count());
        dto.setAdvertisedAddress(settings.getRelayAdvertisedAddress() == null ? "" : settings.getRelayAdvertisedAddress());
        dto.setUpstreamResolver(settings.getRelayUpstreamResolver() == null ? "" : settings.getRelayUpstreamResolver());
        dto.setTcpUseUpstream(settings.isRelayTcpUseUpstream());
        String publicHost = dnsPublicHost(settings);
        dto.setDnsEndpoint(UpstreamDnsEndpoint.formatListener(
                UpstreamDnsEndpoint.Kind.PLAIN, publicHost, settings.getRelayDnsPort()));
        dto.setDohEndpoint(UpstreamDnsEndpoint.formatListener(
                UpstreamDnsEndpoint.Kind.DOH, publicHost, settings.getRelayDohPort()));
        dto.setDoh3Endpoint(UpstreamDnsEndpoint.formatListener(
                UpstreamDnsEndpoint.Kind.DOH3, publicHost, settings.getRelayDoh3Port()));
        dto.setDotEndpoint(UpstreamDnsEndpoint.formatListener(
                UpstreamDnsEndpoint.Kind.DOT, publicHost, settings.getRelayDotPort()));
        dto.setDoqEndpoint(UpstreamDnsEndpoint.formatListener(
                UpstreamDnsEndpoint.Kind.DOQ, publicHost, settings.getRelayDoqPort()));
        return dto;
    }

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
            row.setExpiresAt(formatInstant(user.getExpiresAt()));
            row.setBytesUp(user.getBytesUp());
            row.setBytesDown(user.getBytesDown());
            row.setActiveConnections(userService.activeConnections(user.getId()));
            row.setUpBps(speed.upBytesPerSec());
            row.setDownBps(speed.downBytesPerSec());
            row.setLastUsedAt(formatInstant(user.getLastUsedAt()));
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
            form.setExpiresAt(DATE_FMT.format(user.getExpiresAt().atZone(appZoneId).toLocalDate()));
        }
        return form;
    }

    @Override
    public void createUser(UserFormGWTDTO form) throws AdminRpcException {
        try {
            userService.create(proxyUserFormMapper.toForm(form));
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to create user", ex);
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
            throw toRpcException("Failed to update user", ex);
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
            throw toRpcException("Failed to delete user", ex);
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
                row.setCreatedAt(formatInstant(key.getCreatedAt()));
                dto.getKeys().add(row);
            }
            return dto;
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to load SSH access", ex);
        }
    }

    @Override
    public void setSshPasswordEnabled(String userId, boolean enabled) throws AdminRpcException {
        try {
            userService.setSshPasswordEnabled(userId, enabled);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to update SSH password", ex);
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
            throw toRpcException("Failed to issue SSH key", ex);
        }
    }

    @Override
    public void revokeSshKey(String userId, long keyId) throws AdminRpcException {
        try {
            sshUserKeyService.revoke(userId, keyId);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to revoke SSH key", ex);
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
            throw toRpcException("Failed to save directory settings", ex);
        }
    }

    @Override
    public DirectoryStatusGWTDTO testDirectoryConnection(DirectorySettingsGWTDTO form) throws AdminRpcException {
        try {
            AppSettings candidate = settingsService.get();
            directorySettingsMapper.apply(candidate, form);
            return toStatusGWTDTO(adDirectoryService.test(candidate));
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to test directory connection", ex);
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
            throw toRpcException("Failed to update group", ex);
        }
    }

    @Override
    public void removeProxyGroup(long id) throws AdminRpcException {
        try {
            proxyGroupService.remove(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to remove group", ex);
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
            throw toRpcException("Failed to list AD groups", ex);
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
            throw toRpcException("Failed to import AD groups", ex);
        }
    }

    private DirectoryStatusGWTDTO toStatusGWTDTO(DirectoryStatus status) {
        DirectoryStatusGWTDTO dto = new DirectoryStatusGWTDTO();
        dto.setKeytabReadable(status.keytabReadable());
        dto.setKeytabMessage(status.keytabMessage());
        dto.setDomain(status.domain());
        dto.setLastLdapError(status.lastLdapError());
        dto.setLastLdapErrorAt(formatInstant(status.lastLdapErrorAt()));
        dto.setLastLdapSuccessAt(formatInstant(status.lastLdapSuccessAt()));
        return dto;
    }

    @Override
    public SftpPageGWTDTO getSftpAccess() {
        AppSettings settings = settingsService.get();
        SftpPageGWTDTO page = new SftpPageGWTDTO();
        page.setSshEnabled(settings.isSshEnabled());
        page.setSshRunning(proxyServerManager.isSshRunning());
        page.setSshPort(settings.getSshPort());
        Map<String, SftpAccess> access = new HashMap<>();
        for (SftpAccess row : sftpAccessService.findAll()) {
            access.put(row.getUserId(), row);
        }
        for (ProxyUser user : userService.findAll()) {
            SftpUserRowGWTDTO row = new SftpUserRowGWTDTO();
            row.setUserId(user.getId());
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
            throw toRpcException("Failed to save SFTP access", ex);
        }
    }

    @Override
    public void removeSftpAccess(String userId) throws AdminRpcException {
        try {
            sftpAccessService.remove(userId);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to remove SFTP access", ex);
        }
    }

    @Override
    public DirectoryListingGWTDTO listServerDirectories(String path) throws AdminRpcException {
        try {
            DirectoryListing listing = ServerDirectoryUtils.list(path);
            DirectoryListingGWTDTO dto = new DirectoryListingGWTDTO();
            dto.setPath(listing.path());
            dto.setParent(listing.parent());
            dto.getDirectories().addAll(listing.directories());
            dto.getFiles().addAll(listing.files());
            return dto;
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to list server folders", ex);
        }
    }

    @Override
    public String createServerDirectory(String parentPath, String name) throws AdminRpcException {
        try {
            return ServerDirectoryUtils.create(parentPath, name);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to create folder", ex);
        }
    }

    @Override
    public UpstreamProxiesPageGWTDTO getUpstreamProxies() {
        UpstreamProxiesPageGWTDTO page = new UpstreamProxiesPageGWTDTO();
        page.setProxies(new ArrayList<>());
        for (UpstreamProxy proxy : upstreamProxyService.findAll()) {
            UpstreamProxyRowGWTDTO row = new UpstreamProxyRowGWTDTO();
            row.setId(proxy.getId());
            row.setName(proxy.getName());
            row.setType(toGwtType(proxy.getType()));
            row.setHost(proxy.getHost());
            row.setPort(proxy.getPort());
            row.setUsername(proxy.getUsername());
            row.setSelected(proxy.isSelected());
            row.setAuthEnabled(proxy.hasAuth());
            page.getProxies().add(row);
            if (proxy.isSelected()) {
                page.setSelectedId(proxy.getId());
            }
        }
        page.setOutbound(adminRpcManualMapper.toOutboundGWTDTO(settingsService.get()));
        return page;
    }

    @Override
    public void saveOutboundSettings(OutboundSettingsGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = settingsService.get();
            adminRpcManualMapper.applyOutbound(settings, form);
            settingsService.save(settings);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save outbound settings", ex);
        }
    }

    @Override
    public UpstreamProxyFormGWTDTO getUpstreamProxyForm(Long id) {
        UpstreamProxyFormGWTDTO form = new UpstreamProxyFormGWTDTO();
        if (id == null) {
            form.setCreating(true);
            form.setType(UpstreamProxyTypeGWT.HTTP);
            form.setPort(UpstreamProxyTypeGWT.HTTP.defaultPort());
            return form;
        }
        UpstreamProxy proxy = upstreamProxyService.getRequired(id);
        form.setCreating(false);
        form.setId(proxy.getId());
        form.setName(proxy.getName());
        form.setType(toGwtType(proxy.getType()));
        form.setHost(proxy.getHost());
        form.setPort(proxy.getPort());
        form.setUsername(proxy.getUsername());
        form.setPasswordSaved(StringUtils.isNotBlank(proxy.getPassword()));
        return form;
    }

    @Override
    public void createUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException {
        try {
            upstreamProxyService.create(upstreamProxyFormMapper.toForm(form, true));
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to create upstream proxy", ex);
        }
    }

    @Override
    public void updateUpstreamProxy(UpstreamProxyFormGWTDTO form) throws AdminRpcException {
        if (form.getId() == null) {
            throw new AdminRpcException("Upstream proxy id is required");
        }
        try {
            upstreamProxyService.update(form.getId(), upstreamProxyFormMapper.toForm(form, false));
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to update upstream proxy", ex);
        }
    }

    @Override
    public void deleteUpstreamProxy(long id) {
        upstreamProxyService.delete(id);
    }

    @Override
    public void selectUpstreamProxy(long id) throws AdminRpcException {
        try {
            upstreamProxyService.select(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to select upstream proxy", ex);
        }
    }

    @Override
    public void clearUpstreamProxySelection() {
        upstreamProxyService.clearSelection();
    }

    @Override
    public HttpRequestHeadersPageGWTDTO getHttpRequestHeaders() {
        HttpRequestHeadersPageGWTDTO page = new HttpRequestHeadersPageGWTDTO();
        page.setHeaders(new ArrayList<>());
        for (HttpRequestHeader header : requestHeaderService.findAll()) {
            HttpRequestHeaderRowGWTDTO row = new HttpRequestHeaderRowGWTDTO();
            row.setId(header.getId());
            row.setName(header.getName());
            row.setValue(header.getValue() == null ? "" : header.getValue());
            page.getHeaders().add(row);
        }
        return page;
    }

    @Override
    public void addHttpRequestHeader(String name, String value) throws AdminRpcException {
        try {
            requestHeaderService.add(name, value);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to add strip header", ex);
        }
    }

    @Override
    public void deleteHttpRequestHeader(long id) throws AdminRpcException {
        try {
            requestHeaderService.delete(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete strip header", ex);
        }
    }

    @Override
    public SettingsGWTDTO getSettings() {
        SettingsGWTDTO dto = adminRpcManualMapper.toSettingsGWTDTO(settingsService.get());
        for (ProxyAllow allow : proxyAllowService.allows()) {
            dto.getProxyAllows().add(allowRow(allow.getId(), allow.getCidr()));
        }
        return dto;
    }

    @Override
    public void saveSettings(SettingsGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = settingsService.get();
            appSettingsMapper.apply(settings, form);
            settingsService.save(settings);
            proxyServerManager.restart();
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save settings", ex);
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
            throw toRpcException("Failed to change password", ex);
        }
    }

    @Override
    public void saveAdminUiLockout(boolean enabled, int maxAttempts, int lockMinutes) throws AdminRpcException {
        try {
            adminUiLockoutService.updatePolicy(enabled, maxAttempts, lockMinutes);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save admin UI lockout", ex);
        }
    }

    @Override
    public EncryptionGWTDTO getEncryption() {
        AppSettings settings = settingsService.get();
        EncryptionGWTDTO dto = adminRpcManualMapper.toEncryptionGWTDTO(settings);
        dto.setAcmeOrdering(acmeCertificateService.isOrdering());
        dto.setTlsStatus(tlsStatusMapper.toDto(tlsService.status(settings), appZoneId));
        return dto;
    }

    @Override
    public TlsStatusGWTDTO previewEncryption(EncryptionGWTDTO form) throws AdminRpcException {
        try {
            AppSettings preview = appSettingsMapper.copy(settingsService.get());
            adminRpcManualMapper.applyEncryption(preview, form);
            return tlsStatusMapper.toDto(tlsService.status(preview), appZoneId);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to preview encryption", ex);
        }
    }

    @Override
    public void saveEncryption(EncryptionGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = settingsService.get();
            adminRpcManualMapper.applyEncryption(settings, form);
            tlsService.validateSettingsOrThrow(settings);
            if (settings.isSelfSignedEnabled()) {
                selfSignedCertificateService.ensureServer(settings);
            }
            settingsService.save(settings);
            proxyServerManager.restart();
            if (settings.isAcmeEnabled()) {
                acmeCertificateService.orderInBackground();
            }
        } catch (Exception ex) {
            throw toRpcException("Failed to save encryption settings", ex);
        }
    }

    @Override
    public void resetAcmeAccount() throws AdminRpcException {
        try {
            acmeCertificateService.resetAccount();
            if (settingsService.get().isAcmeEnabled()) {
                acmeCertificateService.orderInBackground();
            }
        } catch (IOException | RuntimeException ex) {
            throw toRpcException("Failed to reset ACME account", ex);
        }
    }

    @Override
    public RelayPageGWTDTO getRelayPage() {
        AppSettings settings = settingsService.get();
        RelayPageGWTDTO page = new RelayPageGWTDTO();
        page.setDnsEnabled(settings.isRelayDnsEnabled());
        page.setDnsBindHost(settings.getRelayDnsBindHost());
        page.setDnsPort(settings.getRelayDnsPort());
        page.setTcpEnabled(settings.isRelayTcpEnabled());
        page.setTcpBindHost(settings.getRelayTcpBindHost());
        page.setTcpPort(settings.getRelayTcpPort());
        page.setTcpUseUpstream(settings.isRelayTcpUseUpstream());
        page.setDohEnabled(settings.isRelayDohEnabled());
        page.setDohBindHost(settings.getRelayDohBindHost());
        page.setDohPort(settings.getRelayDohPort());
        page.setDoh3Enabled(settings.isRelayDoh3Enabled());
        page.setDoh3BindHost(settings.getRelayDoh3BindHost());
        page.setDoh3Port(settings.getRelayDoh3Port());
        page.setDotEnabled(settings.isRelayDotEnabled());
        page.setDotBindHost(settings.getRelayDotBindHost());
        page.setDotPort(settings.getRelayDotPort());
        page.setDoqEnabled(settings.isRelayDoqEnabled());
        page.setDoqBindHost(settings.getRelayDoqBindHost());
        page.setDoqPort(settings.getRelayDoqPort());
        page.setAdvertisedAddress(settings.getRelayAdvertisedAddress() == null ? "" : settings.getRelayAdvertisedAddress());
        page.setUpstreamResolver(settings.getRelayUpstreamResolver());
        page.setBindHostOptions(new ArrayList<>(LocalBindAddresses.optionsIncluding(
                settings.getRelayDnsBindHost(), settings.getRelayTcpBindHost(),
                settings.getRelayDohBindHost(), settings.getRelayDoh3BindHost(),
                settings.getRelayDotBindHost(), settings.getRelayDoqBindHost())));
        for (DnsAllow allow : dnsAllowService.dnsAllows()) {
            page.getDnsAllows().add(allowRow(allow.getId(), allow.getCidr()));
        }
        for (DohAllow allow : dnsAllowService.dohAllows()) {
            page.getDohAllows().add(allowRow(allow.getId(), allow.getCidr()));
        }
        for (Doh3Allow allow : dnsAllowService.doh3Allows()) {
            page.getDoh3Allows().add(allowRow(allow.getId(), allow.getCidr()));
        }
        for (DotAllow allow : dnsAllowService.dotAllows()) {
            page.getDotAllows().add(allowRow(allow.getId(), allow.getCidr()));
        }
        for (DoqAllow allow : dnsAllowService.doqAllows()) {
            page.getDoqAllows().add(allowRow(allow.getId(), allow.getCidr()));
        }
        for (RelayTcpAllow allow : relayAllowService.tcpAllows()) {
            page.getTcpAllows().add(allowRow(allow.getId(), allow.getCidr()));
        }
        for (RelayRoute route : dnsRelayRouteService.findAll()) {
            if (route.getMode() == RelayRouteMode.HTTPS) {
                continue;
            }
            page.getRoutes().add(toRow(route));
        }
        return page;
    }

    @Override
    public SitesPageGWTDTO getSitesPage() {
        AppSettings settings = settingsService.get();
        SitesPageGWTDTO page = new SitesPageGWTDTO();
        page.setEnabled(settings.isSiteEnabled());
        page.setBindHost(settings.getSiteBindHost());
        page.setPort(settings.getSitePort());
        page.setRunning(siteRuntime.isRunning());
        page.setBindHostOptions(new ArrayList<>(LocalBindAddresses.optionsIncluding(settings.getSiteBindHost())));
        page.setAcmeTermsAccepted(settings.isAcmeTermsAccepted());
        for (SiteHeaders.Rule rule : SiteHeaders.defaults()) {
            page.getDefaultHeaders().add(new SiteHeaderRowGWTDTO(rule.name(), rule.value()));
        }
        for (RelayRoute route : siteService.sites()) {
            page.getSites().add(toSiteRow(route));
        }
        return page;
    }

    @Override
    public void saveSiteSettings(SitesPageGWTDTO form) throws AdminRpcException {
        try {
            siteService.saveSettings(form.isEnabled(), form.getBindHost(), form.getPort());
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save site settings", ex);
        }
    }

    @Override
    public void saveSite(SiteRowGWTDTO form) throws AdminRpcException {
        try {
            SiteForm site = new SiteForm();
            site.setId(form.getId());
            site.setName(form.getName());
            site.setUpstreamHost(form.getUpstreamHost());
            site.setUpstreamPort(portOrNull(form.getUpstreamPort()));
            site.setEnabled(form.isEnabled());
            site.setCertificateSource(form.getCertificateSource() == null
                    ? SiteCertificateSource.MANUAL : SiteCertificateSource.valueOf(form.getCertificateSource().name()));
            site.setCertificateChain(form.getCertificateChain());
            site.setCertificatePath(form.getCertificatePath());
            site.setPrivateKey(form.getPrivateKey());
            site.setPrivateKeyPath(form.getPrivateKeyPath());
            site.setPrivateKeySaved(form.isPrivateKeySaved());
            if (site.getCertificateSource() == SiteCertificateSource.SELF_SIGNED) {
                site.setSubject(SelfSignedSubject.of(form.getSubjectCountry(), form.getSubjectState(),
                        form.getSubjectLocality(), form.getSubjectOrganization(), form.getSubjectUnit(),
                        form.getSubjectEmail()));
            }
            site.setAllows(new ArrayList<>(form.getAllows()));
            for (SiteHeaderRowGWTDTO header : form.getHeaders()) {
                site.getHeaders().add(new SiteHeaders.Rule(header.getName(), header.getValue()));
            }
            RelayRoute saved = siteService.save(site);
            if (site.getCertificateSource() == SiteCertificateSource.ACME) {
                acmeCertificateService.orderSiteInBackground(saved.getId(), false);
            }
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save site", ex);
        }
    }

    @Override
    public void deleteSite(long id) throws AdminRpcException {
        try {
            siteService.delete(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete site", ex);
        }
    }

    @Override
    public void orderSiteCertificate(long id) throws AdminRpcException {
        try {
            log.info("Order ACME certificate requested for site id {}", id);
            SiteCertificate certificate = siteService.certificate(id)
                    .orElseThrow(() -> new IllegalArgumentException("Site not found"));
            if (certificate.getSource() != SiteCertificateSource.ACME) {
                throw new IllegalArgumentException("Save the site with an ACME certificate first");
            }
            if (!settingsService.get().isAcmeTermsAccepted()) {
                throw new IllegalArgumentException("Accept the ACME terms on the Encryption page first");
            }
            acmeCertificateService.orderSiteInBackground(id, true);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to order the site certificate", ex);
        }
    }

    private SiteRowGWTDTO toSiteRow(RelayRoute route) {
        SiteRowGWTDTO row = new SiteRowGWTDTO();
        row.setId(route.getId());
        row.setName(route.getName());
        row.setUpstreamHost(route.getUpstreamHost() == null ? "" : route.getUpstreamHost());
        row.setUpstreamPort(route.getUpstreamPort() == null ? "" : Integer.toString(route.getUpstreamPort()));
        row.setEnabled(route.isEnabled());
        SiteCertificate certificate = siteService.certificate(route.getId()).orElse(null);
        row.setCertificateSource(certificate == null
                ? SiteCertificateSourceGWT.MANUAL : SiteCertificateSourceGWT.valueOf(certificate.getSource().name()));
        if (certificate != null) {
            row.setCertificateChain(certificate.getCertificateChain());
            row.setCertificatePath(certificate.getCertificatePath());
            row.setPrivateKeyPath(certificate.getPrivateKeyPath());
            row.setPrivateKeySaved(StringUtils.isNotBlank(certificate.getPrivateKey()));
            row.setSubjectCountry(certificate.getSubjectCountry());
            row.setSubjectState(certificate.getSubjectState());
            row.setSubjectLocality(certificate.getSubjectLocality());
            row.setSubjectOrganization(certificate.getSubjectOrganization());
            row.setSubjectUnit(certificate.getSubjectUnit());
            row.setSubjectEmail(certificate.getSubjectEmail());
        }
        TlsStatus status = siteCatalog.status(route.getId());
        if (status != null) {
            row.setTlsStatus(tlsStatusMapper.toDto(status, appZoneId));
        }
        row.setAcmeOrdering(acmeCertificateService.isOrdering(route.getId()));
        row.setAcmeError(acmeCertificateService.siteError(route.getId()));
        for (SiteAllow allow : siteService.allows(route.getId())) {
            row.getAllows().add(allow.getCidr());
        }
        for (SiteHeader header : siteService.headers(route.getId())) {
            row.getHeaders().add(new SiteHeaderRowGWTDTO(header.getName(), header.getValue()));
        }
        return row;
    }

    @Override
    public void saveRelaySettings(RelayPageGWTDTO form) throws AdminRpcException {
        try {
            AppSettings settings = new AppSettings();
            settings.setRelayDnsEnabled(form.isDnsEnabled());
            settings.setRelayDnsBindHost(form.getDnsBindHost());
            settings.setRelayDnsPort(form.getDnsPort());
            settings.setRelayTcpEnabled(form.isTcpEnabled());
            settings.setRelayTcpBindHost(form.getTcpBindHost());
            settings.setRelayTcpPort(form.getTcpPort());
            settings.setRelayTcpUseUpstream(form.isTcpUseUpstream());
            settings.setRelayDohEnabled(form.isDohEnabled());
            settings.setRelayDohBindHost(form.getDohBindHost());
            settings.setRelayDohPort(form.getDohPort());
            settings.setRelayDoh3Enabled(form.isDoh3Enabled());
            settings.setRelayDoh3BindHost(form.getDoh3BindHost());
            settings.setRelayDoh3Port(form.getDoh3Port());
            settings.setRelayDotEnabled(form.isDotEnabled());
            settings.setRelayDotBindHost(form.getDotBindHost());
            settings.setRelayDotPort(form.getDotPort());
            settings.setRelayDoqEnabled(form.isDoqEnabled());
            settings.setRelayDoqBindHost(form.getDoqBindHost());
            settings.setRelayDoqPort(form.getDoqPort());
            settings.setRelayAdvertisedAddress(form.getAdvertisedAddress());
            settings.setRelayUpstreamResolver(form.getUpstreamResolver());
            dnsRelayRouteService.saveSettings(settings);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save relay settings", ex);
        }
    }

    @Override
    public void saveRelayRoute(RelayRouteRowGWTDTO row) throws AdminRpcException {
        try {
            RelayRoute route = new RelayRoute();
            route.setId(row.getId());
            route.setName(row.getName());
            RelayRouteModeGWT mode = row.getMode() == null ? RelayRouteModeGWT.RELAY : row.getMode();
            route.setMode(RelayRouteMode.valueOf(mode.name()));
            route.setUpstreamHost(row.getUpstreamHost());
            route.setUpstreamPort(portOrNull(row.getUpstreamPort()));
            route.setAnswerAddress(row.getAnswerAddress());
            route.setEnabled(row.isEnabled());
            dnsRelayRouteService.saveRoute(route);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save relay route", ex);
        }
    }

    @Override
    public void saveRelayDnsAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDns(cidr);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save DNS allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDnsAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDns(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete DNS allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDohAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDoh(cidr);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save DoH allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDohAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDoh(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete DoH allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDoh3Allow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDoh3(cidr);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save DoH3 allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDoh3Allow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDoh3(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete DoH3 allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDotAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDot(cidr);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save DoT allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDotAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDot(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete DoT allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDoqAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDoq(cidr);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save DoQ allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDoqAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDoq(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete DoQ allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayTcpAllow(String cidr) throws AdminRpcException {
        try {
            relayAllowService.saveTcp(cidr);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save TCP allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayTcpAllow(long id) throws AdminRpcException {
        try {
            relayAllowService.deleteTcp(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete TCP allowlist entry", ex);
        }
    }

    @Override
    public void saveProxyAllow(String cidr) throws AdminRpcException {
        try {
            proxyAllowService.save(cidr);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to save proxy allowlist entry", ex);
        }
    }

    @Override
    public void deleteProxyAllow(long id) throws AdminRpcException {
        try {
            proxyAllowService.delete(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete proxy allowlist entry", ex);
        }
    }

    private static RelayAllowRowGWTDTO allowRow(Long id, String cidr) {
        RelayAllowRowGWTDTO row = new RelayAllowRowGWTDTO();
        row.setId(id);
        row.setCidr(cidr);
        return row;
    }

    @Override
    public void deleteRelayRoute(long id) throws AdminRpcException {
        try {
            dnsRelayRouteService.delete(id);
        } catch (RuntimeException ex) {
            throw toRpcException("Failed to delete relay route", ex);
        }
    }

    @Override
    public List<RelayQueryRowGWTDTO> getRelayQueryLog() {
        List<RelayQueryRowGWTDTO> rows = new ArrayList<>();
        for (QueryLog.Entry entry : relayQueryLog.recent()) {
            RelayQueryRowGWTDTO row = new RelayQueryRowGWTDTO();
            row.setTime(QUERY_TIME_FMT.format(entry.at().atZone(appZoneId)));
            row.setClient(entry.client());
            row.setProtocol(entry.protocol());
            row.setName(entry.name());
            row.setType(entry.type());
            row.setOutcome(entry.outcome());
            row.setAnswer(entry.answer());
            row.setElapsed(DurationFormatUtils.formatDurationHMS(entry.millis()));
            rows.add(row);
        }
        return rows;
    }

    @Override
    public List<RelayTcpSessionRowGWTDTO> getRelayTcpSessionLog() {
        List<RelayTcpSessionRowGWTDTO> rows = new ArrayList<>();
        for (TcpSessionLog.Entry entry : relayTcpSessionLog.recent()) {
            RelayTcpSessionRowGWTDTO row = new RelayTcpSessionRowGWTDTO();
            row.setTime(QUERY_TIME_FMT.format(entry.at().atZone(appZoneId)));
            row.setClient(entry.client());
            row.setHostname(entry.hostname());
            row.setOutcome(entry.outcome());
            row.setElapsed(DurationFormatUtils.formatDurationHMS(entry.millis()));
            rows.add(row);
        }
        return rows;
    }

    @Override
    public List<UserConnectionRowGWTDTO> getUserConnectionLog() {
        List<UserConnectionRowGWTDTO> rows = new ArrayList<>();
        for (UserConnectionLog.Entry entry : userConnectionLog.recent()) {
            UserConnectionRowGWTDTO row = new UserConnectionRowGWTDTO();
            row.setTime(QUERY_TIME_FMT.format(entry.at().atZone(appZoneId)));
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

    private static RelayRouteRowGWTDTO toRow(RelayRoute route) {
        RelayRouteRowGWTDTO row = new RelayRouteRowGWTDTO();
        row.setId(route.getId());
        row.setName(route.getName());
        row.setMode(toGwtMode(route.getMode()));
        row.setUpstreamHost(route.getUpstreamHost() == null ? "" : route.getUpstreamHost());
        row.setUpstreamPort(route.getUpstreamPort() == null ? "" : Integer.toString(route.getUpstreamPort()));
        row.setAnswerAddress(route.getAnswerAddress() == null ? "" : route.getAnswerAddress());
        row.setEnabled(route.isEnabled());
        return row;
    }

    private static RelayRouteModeGWT toGwtMode(RelayRouteMode mode) {
        if (mode == null) {
            return RelayRouteModeGWT.RELAY;
        }
        return RelayRouteModeGWT.valueOf(mode.name());
    }

    private static UpstreamProxyTypeGWT toGwtType(UpstreamProxyType type) {
        if (type == null) {
            return UpstreamProxyTypeGWT.HTTP;
        }
        return UpstreamProxyTypeGWT.valueOf(type.name());
    }

    private static Integer portOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return HostPort.parsePort(raw);
    }

    private AdminRpcException toRpcException(String action, Throwable ex) {
        log.error(action, ex);
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (StringUtils.isBlank(message)) {
            message = root.getClass().getSimpleName();
        }
        return new AdminRpcException(message);
    }

    private String formatInstant(Instant instant) {
        if (instant == null) {
            return null;
        }
        return DATE_TIME_FMT.format(instant.atZone(appZoneId));
    }

    private static String bindLabel(boolean running, String host, int port) {
        return running ? host + ":" + port : "stopped";
    }

    private static String dnsPublicHost(AppSettings settings) {
        String serverName = settings.getHttpsServerName();
        if (serverName != null && !serverName.isBlank()) {
            return serverName.trim();
        }
        String advertised = settings.getRelayAdvertisedAddress();
        if (advertised != null && !advertised.isBlank()) {
            return advertised.trim();
        }
        return "";
    }
}
