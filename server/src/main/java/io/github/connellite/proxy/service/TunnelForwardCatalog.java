package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.TunnelForward;
import io.github.connellite.proxy.repository.TunnelForwardRepository;
import io.github.connellite.proxy.tunnel.connection.ForwardBinding;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

/** TCP forwards for this station. Rebuilt after a row is saved. An empty table listens nowhere. */
@Component
@RequiredArgsConstructor
public class TunnelForwardCatalog {

    private final TunnelForwardRepository repository;
    private final PlatformTransactionManager transactionManager;

    private volatile List<ForwardBinding> forwards = List.of();

    public List<ForwardBinding> forwards() {
        return forwards;
    }

    public void reload() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        List<ForwardBinding> loaded = template.execute(status -> bindings(repository.findAllByOrderByListenPortAsc()));
        if (loaded != null) {
            forwards = loaded;
        }
    }

    private static List<ForwardBinding> bindings(List<TunnelForward> rows) {
        List<ForwardBinding> bindings = new ArrayList<>();
        if (rows == null) {
            return List.of();
        }
        for (TunnelForward row : rows) {
            bindings.add(new ForwardBinding(
                    row.getLabel() == null ? "" : row.getLabel(),
                    row.getListenHost(),
                    row.getListenPort(),
                    row.getTargetHost(),
                    row.getTargetPort()));
        }
        return List.copyOf(bindings);
    }
}
