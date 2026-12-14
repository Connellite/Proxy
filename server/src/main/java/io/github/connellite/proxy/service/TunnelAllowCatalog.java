package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.TunnelRelayAllow;
import io.github.connellite.proxy.repository.TunnelRelayAllowRepository;
import io.github.connellite.proxy.util.AllowNetworks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

/** Accept filter for the SSH bridge. Rebuilt after a CIDR row is saved. */
@Slf4j
@Component
@RequiredArgsConstructor
public class TunnelAllowCatalog {

    private final TunnelRelayAllowRepository repository;
    private final PlatformTransactionManager transactionManager;

    private volatile AllowNetworks networks = AllowNetworks.everyone();

    public AllowNetworks networks() {
        return networks;
    }

    public void reload() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        AllowNetworks loaded = template.execute(status -> networks(repository.findAllByOrderByCidrAsc()));
        if (loaded != null) {
            networks = loaded;
        }
    }

    private static AllowNetworks networks(List<TunnelRelayAllow> rows) {
        List<String> valid = new ArrayList<>();
        if (rows != null) {
            for (TunnelRelayAllow row : rows) {
                String cidr = row.getCidr();
                if (cidr == null || cidr.isBlank()) {
                    continue;
                }
                try {
                    valid.add(AllowNetworks.canonical(cidr));
                } catch (IllegalArgumentException ex) {
                    log.warn("Skipping invalid tunnel network '{}': {}", cidr, ex.getMessage());
                }
            }
        }
        return AllowNetworks.parseAll(valid);
    }
}
