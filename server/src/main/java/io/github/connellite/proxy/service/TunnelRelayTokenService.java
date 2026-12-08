package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.TunnelRelayToken;
import io.github.connellite.proxy.repository.TunnelRelayTokenRepository;
import io.github.connellite.proxy.tunnel.relay.TunnelRelayRuntime;
import io.github.connellite.proxy.tunnel.relay.TunnelToken;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TunnelRelayTokenService {

    private final TunnelRelayTokenRepository repository;
    private final TunnelRelayRuntime runtime;

    @Transactional(readOnly = true)
    public List<TunnelRelayToken> tokens() {
        return repository.findAllByOrderByIdAsc();
    }

    @Transactional
    public void add(String description) {
        String text = StringUtils.trimToEmpty(description);
        if (text.length() > TunnelRelayToken.DESCRIPTION_MAX) {
            throw new IllegalArgumentException("Description must be at most " + TunnelRelayToken.DESCRIPTION_MAX + " characters");
        }
        TunnelRelayToken row = new TunnelRelayToken();
        row.setToken(TunnelToken.generate());
        row.setDescription(text);
        repository.save(row);
        afterCommit(null);
    }

    @Transactional
    public void delete(long id) {
        TunnelRelayToken row = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Token not found"));
        String token = row.getToken();
        repository.delete(row);
        afterCommit(token);
    }

    private void afterCommit(String removed) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (removed == null) {
                    runtime.refreshTokens();
                } else {
                    runtime.removeToken(removed);
                }
            }
        });
    }
}
