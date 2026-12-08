package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.TunnelStation;
import io.github.connellite.proxy.repository.TunnelStationRepository;
import io.github.connellite.proxy.tunnel.relay.TunnelStationStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TunnelStationService implements TunnelStationStore {

    private final TunnelStationRepository repository;

    @Override
    @Transactional
    public void remember(String uuid) {
        Instant now = Instant.now();
        TunnelStation row = repository.findById(uuid).orElseGet(TunnelStation::new);
        if (row.getUuid() == null) {
            row.setUuid(uuid);
            row.setFirstSeen(now);
        }
        row.setLastSeen(now);
        repository.save(row);
    }

    @Transactional(readOnly = true)
    public List<TunnelStation> list() {
        return repository.findAllByOrderByLastSeenDesc();
    }
}
