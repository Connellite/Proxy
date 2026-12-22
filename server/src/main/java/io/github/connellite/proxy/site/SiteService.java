package io.github.connellite.proxy.site;

import io.github.connellite.proxy.dns.DnsRelayRouteService;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.SiteForm;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.model.RelayRouteMode;
import io.github.connellite.proxy.model.SiteAllow;
import io.github.connellite.proxy.model.SiteCertificate;
import io.github.connellite.proxy.model.SiteCertificateSource;
import io.github.connellite.proxy.model.SiteHeader;
import io.github.connellite.proxy.repository.RelayRouteRepository;
import io.github.connellite.proxy.repository.SiteAllowRepository;
import io.github.connellite.proxy.repository.SiteCertificateRepository;
import io.github.connellite.proxy.repository.SiteHeaderRepository;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.tls.SelfSignedCertificateService;
import io.github.connellite.proxy.tls.SelfSignedSubject;
import io.github.connellite.proxy.tls.TlsCertificateValidator;
import io.github.connellite.proxy.tls.TlsService;
import io.github.connellite.proxy.util.AllowNetworks;
import io.github.connellite.proxy.util.HostPort;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** Published sites: a {@link RelayRouteMode#HTTPS} route with its certificate, networks and headers. */
@Service
@RequiredArgsConstructor
public class SiteService {

    private final DnsRelayRouteService routeService;
    private final RelayRouteRepository routes;
    private final SiteCertificateRepository certificates;
    private final SiteAllowRepository allows;
    private final SiteHeaderRepository headers;
    private final SettingsService settingsService;
    private final SiteRuntime runtime;
    private final SelfSignedCertificateService selfSigned;

    @Transactional(readOnly = true)
    public List<RelayRoute> sites() {
        return routes.findAllByOrderByNameAsc().stream()
                .filter(route -> route.getMode() == RelayRouteMode.HTTPS)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<SiteCertificate> certificate(long routeId) {
        return certificates.findByRoute_Id(routeId);
    }

    @Transactional(readOnly = true)
    public List<SiteAllow> allows(long routeId) {
        return allows.findAllByRoute_IdOrderByCidrAsc(routeId);
    }

    @Transactional(readOnly = true)
    public List<SiteHeader> headers(long routeId) {
        return headers.findAllByRoute_IdOrderByIdAsc(routeId);
    }

    /** Route, certificate, networks and headers in one transaction; the catalogs reload after commit. */
    @Transactional
    public RelayRoute save(SiteForm form) {
        List<String> cidrs = canonicalCidrs(form.getAllows());
        List<SiteHeaders.Rule> rules = validHeaders(form.getHeaders());

        RelayRoute route = new RelayRoute();
        route.setId(form.getId());
        route.setName(form.getName());
        route.setMode(RelayRouteMode.HTTPS);
        route.setUpstreamHost(form.getUpstreamHost());
        route.setUpstreamPort(form.getUpstreamPort());
        route.setEnabled(form.isEnabled());
        route.setProxyRedirect(form.isProxyRedirect());
        RelayRoute saved = routeService.saveRoute(route);

        SiteCertificate certificate = certificates.findByRoute_Id(saved.getId()).orElseGet(() -> {
            SiteCertificate created = new SiteCertificate();
            created.setRoute(saved);
            return created;
        });
        applyCertificate(certificate, form);
        if (certificate.getSource() == SiteCertificateSource.MANUAL && saved.isEnabled()) {
            requireValidPair(saved.getName(), certificate);
        }
        if (certificate.getSource() == SiteCertificateSource.SELF_SIGNED) {
            try {
                selfSigned.ensureSite(saved.getName(), certificate);
            } catch (Exception ex) {
                throw new IllegalStateException("Self-signed certificate: " + ex.getMessage(), ex);
            }
        }
        certificates.save(certificate);

        allows.deleteByRoute_Id(saved.getId());
        headers.deleteByRoute_Id(saved.getId());
        // Inserts flush before deletes, so an unchanged row would hit the unique constraint.
        allows.flush();
        for (String cidr : cidrs) {
            SiteAllow allow = new SiteAllow();
            allow.setRoute(saved);
            allow.setCidr(cidr);
            allows.save(allow);
        }
        for (SiteHeaders.Rule rule : rules) {
            SiteHeader header = new SiteHeader();
            header.setRoute(saved);
            header.setName(rule.name());
            header.setValue(rule.value());
            headers.save(header);
        }
        return saved;
    }

    @Transactional
    public void delete(long id) {
        RelayRoute route = routes.findById(id).orElseThrow(() -> new IllegalArgumentException("Site not found"));
        if (route.getMode() != RelayRouteMode.HTTPS) {
            throw new IllegalArgumentException("This name is a relay route. Delete it on the Relay tab");
        }
        routeService.delete(id);
    }

    /** Saves the listener and restarts it after commit. A bind failure is reported to the caller. */
    @Transactional
    public void saveSettings(boolean enabled, String bindHost, int port) {
        String host = StringUtils.trimToNull(bindHost);
        if (host == null) {
            throw new IllegalArgumentException("Sites bind address is required");
        }
        int checkedPort = HostPort.parsePort(Integer.toString(port));
        AppSettings settings = settingsService.get();
        if (enabled) {
            refuseShared(settings.isRelayTcpEnabled(), settings.getRelayTcpBindHost(), settings.getRelayTcpPort(),
                    host, checkedPort, "the TCP relay");
            refuseShared(settings.isRelayDohEnabled(), settings.getRelayDohBindHost(), settings.getRelayDohPort(),
                    host, checkedPort, "DoH");
            refuseShared(settings.isRelayDotEnabled(), settings.getRelayDotBindHost(), settings.getRelayDotPort(),
                    host, checkedPort, "DoT");
            refuseShared(settings.isHttpsEnabled(), settings.getHttpsBindHost(), settings.getHttpsPort(),
                    host, checkedPort, "the HTTPS proxy");
            refuseShared(settings.isHttpEnabled(), settings.getHttpBindHost(), settings.getHttpPort(),
                    host, checkedPort, "the HTTP proxy");
        }
        settings.setSiteEnabled(enabled);
        settings.setSiteBindHost(host);
        settings.setSitePort(checkedPort);
        settingsService.save(settings);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                runtime.restart();
            }
        });
    }

    private static void refuseShared(boolean otherEnabled, String otherHost, int otherPort,
                                     String host, int port, String other) {
        if (otherEnabled && otherPort == port && otherHost != null && otherHost.trim().equalsIgnoreCase(host)) {
            throw new IllegalArgumentException("Sites cannot listen on the same address and port as " + other);
        }
    }

    /**
     * The same rules as the server certificate: text or path, a blank key with a saved one keeps it.
     * ACME and self-signed keep the files they issued only while the source stays the same.
     */
    private static void applyCertificate(SiteCertificate certificate, SiteForm form) {
        boolean wasGenerated = certificate.getSource() != SiteCertificateSource.MANUAL;
        SiteCertificateSource source = form.getCertificateSource() == null
                ? SiteCertificateSource.MANUAL : form.getCertificateSource();
        if (source != SiteCertificateSource.MANUAL) {
            if (certificate.getSource() != source) {
                certificate.setCertificatePath(null);
                certificate.setPrivateKeyPath(null);
            }
            certificate.setCertificateChain(null);
            certificate.setPrivateKey(null);
            certificate.setSource(source);
            if (source == SiteCertificateSource.SELF_SIGNED) {
                SelfSignedSubject subject = form.getSubject();
                certificate.setSubjectCountry(subject.country());
                certificate.setSubjectState(subject.state());
                certificate.setSubjectLocality(subject.locality());
                certificate.setSubjectOrganization(subject.organization());
                certificate.setSubjectUnit(subject.unit());
                certificate.setSubjectEmail(subject.email());
            }
            return;
        }
        certificate.setSource(SiteCertificateSource.MANUAL);
        String chain = StringUtils.trimToNull(form.getCertificateChain());
        String chainPath = StringUtils.trimToNull(form.getCertificatePath());
        if (chain != null && chainPath != null) {
            throw new IllegalArgumentException("certificate data and file can't be set together");
        }
        certificate.setCertificateChain(chainPath != null ? null : chain);
        certificate.setCertificatePath(chainPath);

        String key = StringUtils.trimToNull(form.getPrivateKey());
        String keyPath = StringUtils.trimToNull(form.getPrivateKeyPath());
        if (key != null && keyPath != null) {
            throw new IllegalArgumentException("private key data and file can't be set together");
        }
        if (keyPath != null) {
            certificate.setPrivateKeyPath(keyPath);
            certificate.setPrivateKey(null);
        } else if (key != null) {
            certificate.setPrivateKey(key);
            certificate.setPrivateKeyPath(null);
        } else if (form.isPrivateKeySaved() && !wasGenerated) {
            certificate.setPrivateKeyPath(null);
        } else {
            certificate.setPrivateKey(null);
            certificate.setPrivateKeyPath(null);
        }
    }

    private static void requireValidPair(String name, SiteCertificate certificate) {
        TlsCertificateValidator.ValidatedTls validated;
        try {
            byte[] chain = TlsService.readCertificateChain(certificate.getCertificateChain(), certificate.getCertificatePath());
            byte[] key = TlsService.readPrivateKey(certificate.getPrivateKey(), certificate.getPrivateKeyPath());
            if (chain.length == 0 || key.length == 0) {
                throw new IllegalArgumentException(
                        "Both certificate chain and private key are required (PEM content or file paths)");
            }
            validated = TlsCertificateValidator.validate(chain, key, name);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException(ex.getMessage(), ex);
        }
        if (!validated.status().isValidPair()) {
            String warning = validated.status().getWarningValidation();
            throw new IllegalArgumentException(warning != null ? warning : "TLS certificate/private key pair is invalid");
        }
    }

    private static List<String> canonicalCidrs(List<String> raw) {
        Set<String> cidrs = new LinkedHashSet<>();
        if (raw != null) {
            for (String cidr : raw) {
                if (StringUtils.isNotBlank(cidr)) {
                    cidrs.add(AllowNetworks.canonical(cidr));
                }
            }
        }
        return new ArrayList<>(cidrs);
    }

    private static List<SiteHeaders.Rule> validHeaders(List<SiteHeaders.Rule> raw) {
        List<SiteHeaders.Rule> rules = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (raw != null) {
            for (SiteHeaders.Rule rule : raw) {
                String name = SiteHeaders.validName(rule.name());
                if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("Header " + name + " is listed twice");
                }
                rules.add(new SiteHeaders.Rule(name, SiteHeaders.validValue(rule.value())));
            }
        }
        return rules;
    }
}
