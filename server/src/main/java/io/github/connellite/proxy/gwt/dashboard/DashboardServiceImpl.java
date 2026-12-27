package io.github.connellite.proxy.gwt.dashboard;

import io.github.connellite.proxy.client.rpc.dashboard.DashboardService;
import io.github.connellite.proxy.client.rpc.dto.DashboardDnsGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardHostGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardJvmGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.DashboardProxyGWTDTO;
import io.github.connellite.proxy.dns.DnsRelayRouteService;
import io.github.connellite.proxy.dns.server.DnsServer;
import io.github.connellite.proxy.dns.server.Doh3Server;
import io.github.connellite.proxy.dns.server.DohServer;
import io.github.connellite.proxy.dns.server.DoqServer;
import io.github.connellite.proxy.dns.server.DotServer;
import io.github.connellite.proxy.dns.relay.tcp.TcpServer;
import io.github.connellite.proxy.dns.upstream.UpstreamDnsEndpoint;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.host.HostSnapshot;
import io.github.connellite.proxy.host.JvmMetricsService;
import io.github.connellite.proxy.host.SystemMetricsService;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.proxy.ProxyServerManager;
import io.github.connellite.proxy.service.ProxyMetrics;
import io.github.connellite.proxy.service.ProxyUserService;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.site.SiteRuntime;
import io.github.connellite.proxy.util.RuntimeEnvironment;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class DashboardServiceImpl extends GwtRemoteServiceServlet implements DashboardService {

    private final ProxyUserService userService;
    private final SettingsService settingsService;
    private final ProxyServerManager proxyServerManager;
    private final ProxyMetrics proxyMetrics;
    private final DnsRelayRouteService dnsRelayRouteService;
    private final DnsServer relayDnsServer;
    private final TcpServer relayTcpServer;
    private final DohServer relayDohServer;
    private final Doh3Server relayDoh3Server;
    private final DotServer relayDotServer;
    private final DoqServer relayDoqServer;
    private final SiteRuntime siteRuntime;
    private final SystemMetricsService systemMetricsService;
    private final JvmMetricsService jvmMetricsService;

    @Override
    public DashboardProxyGWTDTO getDashboardProxy() {
        AppSettings settings = settingsService.get();
        List<ProxyUser> users = userService.findAll();
        DashboardProxyGWTDTO dto = new DashboardProxyGWTDTO();
        dto.setHttpRunning(proxyServerManager.isHttpRunning());
        dto.setHttpsRunning(proxyServerManager.isHttpsRunning());
        dto.setSocksRunning(proxyServerManager.isSocksRunning());
        dto.setSshRunning(proxyServerManager.isSshRunning());
        dto.setWebProxyRunning(proxyServerManager.isWebProxyRunning());
        dto.setHttpBind(AdminRpcSupport.bindLabel(dto.isHttpRunning(), settings.getHttpBindHost(), settings.getHttpPort()));
        dto.setHttpsBind(AdminRpcSupport.bindLabel(dto.isHttpsRunning(), settings.getHttpsBindHost(), settings.getHttpsPort()));
        dto.setSocksBind(AdminRpcSupport.bindLabel(dto.isSocksRunning(), settings.getSocksBindHost(), settings.getSocksPort()));
        dto.setSshBind(AdminRpcSupport.bindLabel(dto.isSshRunning(), settings.getSshBindHost(), settings.getSshPort()));
        dto.setWebProxyBind(AdminRpcSupport.bindLabel(dto.isWebProxyRunning(),
                settings.getWebProxyBindHost(), settings.getWebProxyPort()));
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
        dto.setSiteRunning(siteRuntime.isRunning());
        dto.setDohRunning(relayDohServer.isRunning());
        dto.setDoh3Running(relayDoh3Server.isRunning());
        dto.setDotRunning(relayDotServer.isRunning());
        dto.setDoqRunning(relayDoqServer.isRunning());
        dto.setDnsBind(AdminRpcSupport.bindLabel(dto.isDnsRunning(), settings.getRelayDnsBindHost(), settings.getRelayDnsPort()));
        dto.setTcpBind(AdminRpcSupport.bindLabel(dto.isTcpRunning(), settings.getRelayTcpBindHost(), settings.getRelayTcpPort()));
        dto.setSiteBind(AdminRpcSupport.bindLabel(dto.isSiteRunning(), settings.getSiteBindHost(), settings.getSitePort()));
        dto.setDohBind(AdminRpcSupport.bindLabel(dto.isDohRunning(), settings.getRelayDohBindHost(), settings.getRelayDohPort()));
        dto.setDoh3Bind(AdminRpcSupport.bindLabel(dto.isDoh3Running(), settings.getRelayDoh3BindHost(), settings.getRelayDoh3Port()));
        dto.setDotBind(AdminRpcSupport.bindLabel(dto.isDotRunning(), settings.getRelayDotBindHost(), settings.getRelayDotPort()));
        dto.setDoqBind(AdminRpcSupport.bindLabel(dto.isDoqRunning(), settings.getRelayDoqBindHost(), settings.getRelayDoqPort()));
        dto.setDnsPort(settings.getRelayDnsPort());
        dto.setTcpPort(settings.getRelayTcpPort());
        dto.setSitePort(settings.getSitePort());
        dto.setDohPort(settings.getRelayDohPort());
        dto.setDoh3Port(settings.getRelayDoh3Port());
        dto.setDotPort(settings.getRelayDotPort());
        dto.setDoqPort(settings.getRelayDoqPort());
        dto.setRouteCount(routes.size());
        dto.setEnabledRouteCount((int) routes.stream().filter(RelayRoute::isEnabled).count());
        dto.setAdvertisedAddress(settings.getRelayAdvertisedAddress() == null ? "" : settings.getRelayAdvertisedAddress());
        dto.setUpstreamResolver(settings.getRelayUpstreamResolver() == null ? "" : settings.getRelayUpstreamResolver());
        dto.setTcpUseUpstream(settings.isRelayTcpUseUpstream());
        String publicHost = AdminRpcSupport.dnsPublicHost(settings);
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
    public DashboardHostGWTDTO getDashboardHost() {
        HostSnapshot snapshot = systemMetricsService.snapshot();
        DashboardHostGWTDTO dto = new DashboardHostGWTDTO();
        dto.setCpuPercent(snapshot.getCpuPercent());
        dto.setCpuUserPercent(snapshot.getCpuUserPercent());
        dto.setCpuSystemPercent(snapshot.getCpuSystemPercent());
        dto.setCpuIowaitPercent(snapshot.getCpuIowaitPercent());
        dto.setCpuStealPercent(snapshot.getCpuStealPercent());
        dto.setCpuIdlePercent(snapshot.getCpuIdlePercent());
        dto.setLogicalProcessors(snapshot.getLogicalProcessors());
        dto.setMemoryUsed(snapshot.getMemoryUsed());
        dto.setMemoryTotal(snapshot.getMemoryTotal());
        dto.setSwapUsed(snapshot.getSwapUsed());
        dto.setSwapTotal(snapshot.getSwapTotal());
        dto.setDiskUsed(snapshot.getDiskUsed());
        dto.setDiskTotal(snapshot.getDiskTotal());
        dto.setInodesFreePercent(snapshot.getInodesFreePercent());
        dto.setProcessUptimeMillis(snapshot.getProcessUptimeMillis());
        dto.setOsUptimeSeconds(snapshot.getOsUptimeSeconds());
        dto.setLoad1(snapshot.getLoad1());
        dto.setLoad5(snapshot.getLoad5());
        dto.setLoad15(snapshot.getLoad15());
        dto.setProcessRss(snapshot.getProcessRss());
        dto.setProcessThreads(snapshot.getProcessThreads());
        dto.setNetworkPercent(snapshot.getNetworkPercent());
        dto.setNetworkBytesPerSecond(snapshot.getNetworkBytesPerSecond());
        dto.setSelectedNetworkInterface(snapshot.getSelectedNetworkInterface());
        dto.setNetworkNames(snapshot.getNetworkNames());
        dto.setNetworkLabels(snapshot.getNetworkLabels());
        return dto;
    }

    @Override
    public void saveNetworkInterface(String name) {
        settingsService.saveNetworkInterfaceName(name);
    }

    @Override
    public DashboardJvmGWTDTO getDashboardJvm() {
        return jvmMetricsService.snapshot();
    }

    @Override
    public boolean isNativeImage() {
        return RuntimeEnvironment.isNativeImage();
    }

    @Override
    public boolean isLinux() {
        return RuntimeEnvironment.isLinux();
    }
}
