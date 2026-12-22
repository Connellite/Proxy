package io.github.connellite.proxy.site;

import io.github.connellite.proxy.dns.utils.DomainHostNameUtils;
import io.github.connellite.proxy.dto.TlsStatus;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.model.RelayRouteMode;
import io.github.connellite.proxy.model.SiteAllow;
import io.github.connellite.proxy.model.SiteCertificate;
import io.github.connellite.proxy.model.SiteHeader;
import io.github.connellite.proxy.repository.RelayRouteRepository;
import io.github.connellite.proxy.repository.SiteAllowRepository;
import io.github.connellite.proxy.repository.SiteCertificateRepository;
import io.github.connellite.proxy.repository.SiteHeaderRepository;
import io.github.connellite.proxy.tls.TlsCertificateValidator;
import io.github.connellite.proxy.tls.TlsService;
import io.github.connellite.proxy.util.AllowNetworks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hot path for the site listener: name to upstream, networks, headers and TLS context.
 * Rebuilt after a commit and after a certificate is issued; open connections keep what they read.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SiteCatalog {

    private final RelayRouteRepository routes;
    private final SiteCertificateRepository certificates;
    private final SiteAllowRepository allows;
    private final SiteHeaderRepository headers;
    private final PlatformTransactionManager transactionManager;

    private volatile Snapshot snapshot = new Snapshot(Map.of(), Map.of());

    /** {@code null} for a name that is not an enabled site. */
    public Site site(String hostname) {
        String name = DomainHostNameUtils.normalizeQuery(hostname);
        return name == null ? null : snapshot.sites().get(name);
    }

    /** Certificate state of a site, enabled or not. {@code null} before the first reload. */
    public TlsStatus status(long routeId) {
        return snapshot.statuses().get(routeId);
    }

    public synchronized void reload() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        Snapshot loaded = template.execute(status -> build());
        if (loaded != null) {
            snapshot = loaded;
        }
    }

    private Snapshot build() {
        Map<Long, SiteCertificate> certificateByRoute = new HashMap<>();
        for (SiteCertificate certificate : certificates.findAll()) {
            certificateByRoute.put(certificate.getRoute().getId(), certificate);
        }
        Map<Long, List<String>> cidrsByRoute = new HashMap<>();
        for (SiteAllow allow : allows.findAll()) {
            cidrsByRoute.computeIfAbsent(allow.getRoute().getId(), id -> new ArrayList<>()).add(allow.getCidr());
        }
        Map<Long, List<SiteHeaders.Rule>> headersByRoute = new HashMap<>();
        for (SiteHeader header : headers.findAll(Sort.by("id"))) {
            headersByRoute.computeIfAbsent(header.getRoute().getId(), id -> new ArrayList<>())
                    .add(new SiteHeaders.Rule(header.getName(), header.getValue()));
        }
        Map<String, Site> sites = new HashMap<>();
        Map<Long, TlsStatus> statuses = new HashMap<>();
        for (RelayRoute route : routes.findAll()) {
            if (route.getMode() != RelayRouteMode.HTTPS || route.getName() == null
                    || route.getUpstreamHost() == null || route.getUpstreamPort() == null) {
                continue;
            }
            TlsCertificateValidator.ValidatedTls tls = tls(route.getName(), certificateByRoute.get(route.getId()));
            statuses.put(route.getId(), tls.status());
            if (!route.isEnabled()) {
                continue;
            }
            sites.put(route.getName(), new Site(
                    route.getId(),
                    route.getName(),
                    route.getUpstreamHost(),
                    route.getUpstreamPort(),
                    route.isProxyRedirect(),
                    networks(route.getName(), cidrsByRoute.getOrDefault(route.getId(), List.of())),
                    List.copyOf(headersByRoute.getOrDefault(route.getId(), List.of())),
                    tls.context()));
        }
        return new Snapshot(Map.copyOf(sites), Map.copyOf(statuses));
    }

    private static TlsCertificateValidator.ValidatedTls tls(String name, SiteCertificate certificate) {
        if (certificate == null) {
            return missing("no certificate");
        }
        try {
            byte[] chain = TlsService.readCertificateChain(certificate.getCertificateChain(), certificate.getCertificatePath());
            byte[] key = TlsService.readPrivateKey(certificate.getPrivateKey(), certificate.getPrivateKeyPath());
            if (chain.length == 0 || key.length == 0) {
                return missing("certificate chain and private key are required");
            }
            TlsCertificateValidator.ValidatedTls validated = TlsCertificateValidator.validate(chain, key, name);
            if (validated.context() == null) {
                log.warn("Site {} has no usable certificate: {}", name, validated.status().getWarningValidation());
            }
            return validated;
        } catch (Exception ex) {
            log.warn("Site {} certificate could not be read: {}", name, ex.getMessage());
            return missing(ex.getMessage());
        }
    }

    private static TlsCertificateValidator.ValidatedTls missing(String warning) {
        TlsStatus status = new TlsStatus();
        status.setWarningValidation(warning);
        return new TlsCertificateValidator.ValidatedTls(status, null);
    }

    private static AllowNetworks networks(String name, List<String> cidrs) {
        List<String> valid = new ArrayList<>();
        for (String cidr : cidrs) {
            try {
                valid.add(AllowNetworks.canonical(cidr));
            } catch (IllegalArgumentException ex) {
                log.warn("Site {} skips invalid network '{}': {}", name, cidr, ex.getMessage());
            }
        }
        return AllowNetworks.parseAll(valid);
    }

    private record Snapshot(Map<String, Site> sites, Map<Long, TlsStatus> statuses) {
    }
}
