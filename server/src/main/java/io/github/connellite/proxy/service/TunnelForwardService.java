package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.TunnelForward;
import io.github.connellite.proxy.repository.TunnelForwardRepository;
import io.github.connellite.proxy.tunnel.connection.TunnelClientRuntime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TunnelForwardService {

    private final TunnelForwardRepository repository;
    private final TunnelForwardCatalog catalog;
    private final TunnelClientRuntime runtime;

    @Transactional(readOnly = true)
    public List<TunnelForward> forwards() {
        return repository.findAllByOrderByListenPortAsc();
    }

    @Transactional
    public void save(String label, String listenHost, int listenPort, String targetHost, int targetPort) {
        String name = label == null ? "" : label.trim();
        if (name.length() > 256) {
            throw new IllegalArgumentException("Label is too long");
        }
        String localHost = host(listenHost);
        String remoteHost = host(targetHost);
        port(listenPort);
        port(targetPort);
        if (repository.existsByListenPort(listenPort)) {
            throw new IllegalArgumentException("Local port is already used");
        }
        TunnelForward row = new TunnelForward();
        row.setLabel(name);
        row.setListenHost(localHost);
        row.setListenPort(listenPort);
        row.setTargetHost(remoteHost);
        row.setTargetPort(targetPort);
        repository.save(row);
        afterCommit();
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new IllegalArgumentException("Forward not found");
        }
        repository.deleteById(id);
        afterCommit();
    }

    private void afterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                catalog.reload();
                runtime.refreshForwards();
            }
        });
    }

    private static String host(String raw) {
        String host = raw == null ? "" : raw.trim();
        if (host.isEmpty() || host.length() > 255 || host.indexOf(' ') >= 0) {
            throw new IllegalArgumentException("Host is required");
        }
        return host;
    }

    private static void port(int port) {
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535");
        }
    }
}
