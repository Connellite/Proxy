package io.github.connellite.proxy.gwt.relay;

import io.github.connellite.proxy.client.rpc.AdminRpcException;
import io.github.connellite.proxy.client.rpc.dto.RelayPageGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayQueryRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteModeGWT;
import io.github.connellite.proxy.client.rpc.dto.RelayRouteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.RelayTcpSessionRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteCertificateSourceGWT;
import io.github.connellite.proxy.client.rpc.dto.SiteHeaderRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SiteRowGWTDTO;
import io.github.connellite.proxy.client.rpc.dto.SitesPageGWTDTO;
import io.github.connellite.proxy.client.rpc.relay.RelayService;
import io.github.connellite.proxy.dns.DnsRelayRouteService;
import io.github.connellite.proxy.dns.relay.RelayAllowService;
import io.github.connellite.proxy.dns.relay.tcp.TcpSessionLog;
import io.github.connellite.proxy.dns.server.DnsAllowService;
import io.github.connellite.proxy.dns.server.QueryLog;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.SiteForm;
import io.github.connellite.proxy.dto.TlsStatus;
import io.github.connellite.proxy.gwt.AdminRpcSupport;
import io.github.connellite.proxy.gwt.GwtRemoteServiceServlet;
import io.github.connellite.proxy.mapper.TlsStatusMapper;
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
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.site.SiteCatalog;
import io.github.connellite.proxy.site.SiteHeaders;
import io.github.connellite.proxy.site.SiteRuntime;
import io.github.connellite.proxy.site.SiteService;
import io.github.connellite.proxy.tls.AcmeCertificateService;
import io.github.connellite.proxy.tls.SelfSignedSubject;
import io.github.connellite.proxy.util.HostPort;
import io.github.connellite.proxy.util.LocalBindAddresses;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.time.DurationFormatUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class RelayServiceImpl extends GwtRemoteServiceServlet implements RelayService {

    private final SettingsService settingsService;
    private final TlsStatusMapper tlsStatusMapper;
    private final AdminRpcSupport rpc;
    private final DnsRelayRouteService dnsRelayRouteService;
    private final RelayAllowService relayAllowService;
    private final DnsAllowService dnsAllowService;
    private final QueryLog relayQueryLog;
    private final TcpSessionLog relayTcpSessionLog;
    private final AcmeCertificateService acmeCertificateService;
    private final SiteService siteService;
    private final SiteCatalog siteCatalog;
    private final SiteRuntime siteRuntime;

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
            page.getDnsAllows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
        }
        for (DohAllow allow : dnsAllowService.dohAllows()) {
            page.getDohAllows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
        }
        for (Doh3Allow allow : dnsAllowService.doh3Allows()) {
            page.getDoh3Allows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
        }
        for (DotAllow allow : dnsAllowService.dotAllows()) {
            page.getDotAllows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
        }
        for (DoqAllow allow : dnsAllowService.doqAllows()) {
            page.getDoqAllows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
        }
        for (RelayTcpAllow allow : relayAllowService.tcpAllows()) {
            page.getTcpAllows().add(AdminRpcSupport.allowRow(allow.getId(), allow.getCidr()));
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
            throw rpc.toRpcException("Failed to save site settings", ex);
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
            site.setProxyRedirect(form.isProxyRedirect());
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
            throw rpc.toRpcException("Failed to save site", ex);
        }
    }

    @Override
    public void deleteSite(long id) throws AdminRpcException {
        try {
            siteService.delete(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete site", ex);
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
            throw rpc.toRpcException("Failed to order the site certificate", ex);
        }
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
            throw rpc.toRpcException("Failed to save relay settings", ex);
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
            throw rpc.toRpcException("Failed to save relay route", ex);
        }
    }

    @Override
    public void saveRelayDnsAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDns(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save DNS allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDnsAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDns(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete DNS allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDohAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDoh(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save DoH allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDohAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDoh(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete DoH allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDoh3Allow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDoh3(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save DoH3 allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDoh3Allow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDoh3(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete DoH3 allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDotAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDot(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save DoT allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDotAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDot(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete DoT allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayDoqAllow(String cidr) throws AdminRpcException {
        try {
            dnsAllowService.saveDoq(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save DoQ allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayDoqAllow(long id) throws AdminRpcException {
        try {
            dnsAllowService.deleteDoq(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete DoQ allowlist entry", ex);
        }
    }

    @Override
    public void saveRelayTcpAllow(String cidr) throws AdminRpcException {
        try {
            relayAllowService.saveTcp(cidr);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to save TCP allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayTcpAllow(long id) throws AdminRpcException {
        try {
            relayAllowService.deleteTcp(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete TCP allowlist entry", ex);
        }
    }

    @Override
    public void deleteRelayRoute(long id) throws AdminRpcException {
        try {
            dnsRelayRouteService.delete(id);
        } catch (RuntimeException ex) {
            throw rpc.toRpcException("Failed to delete relay route", ex);
        }
    }

    @Override
    public List<RelayQueryRowGWTDTO> getRelayQueryLog() {
        List<RelayQueryRowGWTDTO> rows = new ArrayList<>();
        for (QueryLog.Entry entry : relayQueryLog.recent()) {
            RelayQueryRowGWTDTO row = new RelayQueryRowGWTDTO();
            row.setTime(rpc.formatQueryTime(entry.at()));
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
            row.setTime(rpc.formatQueryTime(entry.at()));
            row.setClient(entry.client());
            row.setHostname(entry.hostname());
            row.setOutcome(entry.outcome());
            row.setElapsed(DurationFormatUtils.formatDurationHMS(entry.millis()));
            rows.add(row);
        }
        return rows;
    }

    private SiteRowGWTDTO toSiteRow(RelayRoute route) {
        SiteRowGWTDTO row = new SiteRowGWTDTO();
        row.setProxyRedirect(route.isProxyRedirect());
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
            row.setTlsStatus(tlsStatusMapper.toDto(status, rpc.zoneId()));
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

    private static Integer portOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return HostPort.parsePort(raw);
    }
}
