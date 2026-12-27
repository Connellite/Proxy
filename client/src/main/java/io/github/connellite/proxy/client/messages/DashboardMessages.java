package io.github.connellite.proxy.client.messages;

import com.google.gwt.i18n.client.LocalizableResource.DefaultLocale;
import com.google.gwt.i18n.client.LocalizableResource.Key;
import com.google.gwt.i18n.client.Messages;
import com.google.gwt.safehtml.shared.SafeHtml;

@DefaultLocale("en")
public interface DashboardMessages extends Messages {

    @Key("title")
    String title();

    @Key("tabProxy")
    String tabProxy();

    @Key("tabDns")
    String tabDns();

    @Key("tabTunnel")
    String tabTunnel();

    @Key("sectionZeroOmega")
    String sectionZeroOmega();

    @Key("sectionDnsRelay")
    String sectionDnsRelay();

    @Key("sectionTunnel")
    String sectionTunnel();

    @Key("statRelay")
    String statRelay();

    @Key("statTunnelClient")
    String statTunnelClient();

    @Key("statStations")
    String statStations();

    @Key("statPeers")
    String statPeers();

    @Key("statBridge")
    String statBridge();

    @Key("statIncoming")
    String statIncoming();

    @Key("statHttpProxy")
    String statHttpProxy();

    @Key("statHttpsProxy")
    String statHttpsProxy();

    @Key("statSocksProxy")
    String statSocksProxy();

    @Key("statSshProxy")
    String statSshProxy();

    @Key("statActiveChannels")
    String statActiveChannels();

    @Key("statUsers")
    String statUsers();

    @Key("statTrafficUpSession")
    String statTrafficUpSession();

    @Key("statTrafficDownSession")
    String statTrafficDownSession();

    @Key("statTrafficUpAll")
    String statTrafficUpAll();

    @Key("statTrafficDownAll")
    String statTrafficDownAll();

    @Key("statDns")
    String statDns();

    @Key("statTcpRelay")
    String statTcpRelay();

    @Key("statSites")
    String statSites();

    @Key("statDoh")
    String statDoh();

    @Key("statDoh3")
    String statDoh3();

    @Key("statDot")
    String statDot();

    @Key("statDoq")
    String statDoq();

    @Key("statRoutes")
    String statRoutes();

    @Key("statAdvertised")
    String statAdvertised();

    @Key("statUpstreamResolver")
    String statUpstreamResolver();

    @Key("statTcpViaUpstream")
    String statTcpViaUpstream();

    @Key("zeroOmegaHttp")
    SafeHtml zeroOmegaHttp(int port);

    @Key("zeroOmegaHttps")
    SafeHtml zeroOmegaHttps(int port, String encryptionSection);

    @Key("zeroOmegaSocks")
    SafeHtml zeroOmegaSocks(int port);

    @Key("zeroOmegaSsh")
    SafeHtml zeroOmegaSsh(int port);

    @Key("connectionStrings")
    String connectionStrings();

    @Key("plainDns")
    String plainDns();

    @Key("emptyDnsListeners")
    String emptyDnsListeners();

    @Key("hostCpu")
    String hostCpu(int cores);

    @Key("hostCpuUser")
    String hostCpuUser();

    @Key("hostCpuSystem")
    String hostCpuSystem();

    @Key("hostCpuIowait")
    String hostCpuIowait();

    @Key("hostCpuSteal")
    String hostCpuSteal();

    @Key("hostCpuIdle")
    String hostCpuIdle();

    @Key("hostRam")
    String hostRam(String used, String total);

    @Key("hostSwap")
    String hostSwap(String used, String total);

    @Key("hostStorage")
    String hostStorage(String used, String total);

    @Key("hostInodes")
    String hostInodes(String percent);

    @Key("hostNetwork")
    String hostNetwork(String rate);

    @Key("hostUptime")
    String hostUptime();

    @Key("hostProxy")
    String hostProxy(String uptime);

    @Key("hostOs")
    String hostOs(String uptime);

    @Key("hostLoad")
    String hostLoad();

    @Key("hostUsage")
    String hostUsage();

    @Key("hostRss")
    String hostRss(String bytes);

    @Key("hostThreads")
    String hostThreads(int threads);

    @Key("sectionSystem")
    String sectionSystem();

    @Key("sectionJvm")
    String sectionJvm();

    @Key("jvmHeap")
    String jvmHeap(String used, String total);

    @Key("jvmNonHeap")
    String jvmNonHeap(String used, String total);

    @Key("jvmMetaspace")
    String jvmMetaspace(String used, String total);

    @Key("jvmDirect")
    String jvmDirect(String used, String total);

    @Key("jvmUptime")
    String jvmUptime();

    @Key("jvmUptimeValue")
    String jvmUptimeValue(String uptime);

    @Key("jvmThreads")
    String jvmThreads();

    @Key("jvmThreadsLive")
    String jvmThreadsLive(int count);

    @Key("jvmThreadsDaemon")
    String jvmThreadsDaemon(int count);

    @Key("jvmThreadsPeak")
    String jvmThreadsPeak(int count);

    @Key("jvmGc")
    String jvmGc();

    @Key("jvmGcLine")
    String jvmGcLine(String count, String time);

    @Key("jvmClasses")
    String jvmClasses(String loaded, String unloaded);
}
