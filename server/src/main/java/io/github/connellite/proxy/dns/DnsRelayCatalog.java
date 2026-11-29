package io.github.connellite.proxy.dns;

import com.google.common.net.InetAddresses;
import io.github.connellite.proxy.dns.upstream.UpstreamDnsEndpoint;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.model.DnsAllow;
import io.github.connellite.proxy.model.Doh3Allow;
import io.github.connellite.proxy.model.DohAllow;
import io.github.connellite.proxy.model.DoqAllow;
import io.github.connellite.proxy.model.DotAllow;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.model.RelayRouteMode;
import io.github.connellite.proxy.model.RelayTcpAllow;
import io.github.connellite.proxy.repository.DnsAllowRepository;
import io.github.connellite.proxy.repository.Doh3AllowRepository;
import io.github.connellite.proxy.repository.DohAllowRepository;
import io.github.connellite.proxy.repository.DoqAllowRepository;
import io.github.connellite.proxy.repository.DotAllowRepository;
import io.github.connellite.proxy.repository.RelayRouteRepository;
import io.github.connellite.proxy.repository.RelayTcpAllowRepository;
import io.github.connellite.proxy.service.SettingsService;
import io.github.connellite.proxy.util.AllowNetworks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Hot path for DNS and TCP. Rebuilt from the table after a commit. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DnsRelayCatalog {

    private final RelayRouteRepository repository;
    private final DnsAllowRepository dnsAllows;
    private final DohAllowRepository dohAllows;
    private final Doh3AllowRepository doh3Allows;
    private final DotAllowRepository dotAllows;
    private final DoqAllowRepository doqAllows;
    private final RelayTcpAllowRepository tcpAllows;
    private final SettingsService settingsService;
    private final PlatformTransactionManager transactionManager;

    private volatile DnsRelaySnapshot snapshot = DnsRelaySnapshot.defaults();

    public DnsRelaySnapshot current() {
        return snapshot;
    }

    public void reload() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        DnsRelaySnapshot loaded = template.execute(status -> build(
                repository.findAll(),
                dnsAllows.findAllByOrderByCidrAsc(),
                dohAllows.findAllByOrderByCidrAsc(),
                doh3Allows.findAllByOrderByCidrAsc(),
                dotAllows.findAllByOrderByCidrAsc(),
                doqAllows.findAllByOrderByCidrAsc(),
                tcpAllows.findAllByOrderByCidrAsc(),
                settingsService.get()));
        if (loaded != null) {
            snapshot = loaded;
        }
    }

    static DnsRelaySnapshot build(List<RelayRoute> rows,
                                  List<DnsAllow> dnsRows,
                                  List<DohAllow> dohRows,
                                  List<Doh3Allow> doh3Rows,
                                  List<DotAllow> dotRows,
                                  List<DoqAllow> doqRows,
                                  List<RelayTcpAllow> tcpRows,
                                  AppSettings settings) {
        InetAddress advertised = parseAddress(settings.getRelayAdvertisedAddress());
        UpstreamDnsEndpoint resolver = resolver(settings.getRelayUpstreamResolver());
        List<DnsRelaySnapshot.Route> routes = new ArrayList<>();
        for (RelayRoute row : rows) {
            if (!row.isEnabled() || row.getName() == null || row.getMode() == null) {
                continue;
            }
            InetAddress answer = null;
            if (row.getMode() == RelayRouteMode.ADDRESS) {
                answer = parseAddress(row.getAnswerAddress());
                if (answer == null) {
                    continue;
                }
            }
            routes.add(new DnsRelaySnapshot.Route(row.getName(), row.getMode(), row.getUpstreamHost(),
                    row.getUpstreamPort(), answer));
        }
        return DnsRelaySnapshot.builder()
                .routes(routes)
                .advertisedAddress(advertised)
                .upstreamResolver(resolver)
                .dnsEnabled(settings.isRelayDnsEnabled())
                .dnsBindHost(settings.getRelayDnsBindHost())
                .dnsPort(settings.getRelayDnsPort())
                .tcpEnabled(settings.isRelayTcpEnabled())
                .tcpBindHost(settings.getRelayTcpBindHost())
                .tcpPort(settings.getRelayTcpPort())
                .dohEnabled(settings.isRelayDohEnabled())
                .dohBindHost(settings.getRelayDohBindHost())
                .dohPort(settings.getRelayDohPort())
                .doqEnabled(settings.isRelayDoqEnabled())
                .doqBindHost(settings.getRelayDoqBindHost())
                .doqPort(settings.getRelayDoqPort())
                .dotEnabled(settings.isRelayDotEnabled())
                .dotBindHost(settings.getRelayDotBindHost())
                .dotPort(settings.getRelayDotPort())
                .doh3Enabled(settings.isRelayDoh3Enabled())
                .doh3BindHost(settings.getRelayDoh3BindHost())
                .doh3Port(settings.getRelayDoh3Port())
                .dnsAllow(cidrs(dnsRows, DnsAllow::getCidr))
                .dohAllow(cidrs(dohRows, DohAllow::getCidr))
                .doh3Allow(cidrs(doh3Rows, Doh3Allow::getCidr))
                .dotAllow(cidrs(dotRows, DotAllow::getCidr))
                .doqAllow(cidrs(doqRows, DoqAllow::getCidr))
                .tcpAllow(cidrs(tcpRows, RelayTcpAllow::getCidr))
                .tcpUseUpstream(settings.isRelayTcpUseUpstream())
                .build();
    }

    private static <T> AllowNetworks cidrs(List<T> rows, Function<T, String> cidr) {
        return networks(rows == null ? List.of() : rows.stream().map(cidr).toList());
    }

    private static AllowNetworks networks(List<String> cidrs) {
        List<String> valid = new ArrayList<>();
        for (String cidr : cidrs) {
            if (cidr == null || cidr.isBlank()) {
                continue;
            }
            try {
                valid.add(AllowNetworks.canonical(cidr));
            } catch (IllegalArgumentException ex) {
                log.warn("Skipping invalid allowlist entry '{}': {}", cidr, ex.getMessage());
            }
        }
        return AllowNetworks.parseAll(valid);
    }

    private static UpstreamDnsEndpoint resolver(String raw) {
        try {
            return UpstreamDnsEndpoint.parse(raw);
        } catch (IllegalArgumentException ex) {
            log.warn("Invalid upstream resolver '{}', using {}", raw, UpstreamDnsEndpoint.DEFAULT);
            return UpstreamDnsEndpoint.DEFAULT;
        }
    }

    static InetAddress parseAddress(String raw) {
        if (raw == null || raw.isBlank() || !InetAddresses.isInetAddress(raw.trim())) {
            return null;
        }
        InetAddress address = InetAddresses.forString(raw.trim());
        if (address.isAnyLocalAddress()) {
            return null;
        }
        return address;
    }
}
