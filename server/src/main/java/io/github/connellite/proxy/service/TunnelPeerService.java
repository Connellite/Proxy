package io.github.connellite.proxy.service;

import io.github.connellite.proxy.model.TunnelPeer;
import io.github.connellite.proxy.repository.TunnelPeerRepository;
import io.github.connellite.proxy.tunnel.TunnelFrames;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TunnelPeerService {

    private final TunnelPeerRepository repository;

    @Transactional(readOnly = true)
    public List<TunnelPeer> list() {
        return repository.findAllByOrderByIdAsc();
    }

    @Transactional
    public void save(String uuid, boolean autoConnect) {
        if (!TunnelFrames.isUuid(uuid)) {
            throw new IllegalArgumentException("Station code must be a UUID");
        }
        if (autoConnect) {
            for (TunnelPeer other : repository.findByAutoConnectTrue()) {
                if (!uuid.equals(other.getPeerUuid())) {
                    other.setAutoConnect(false);
                    repository.save(other);
                }
            }
        }
        TunnelPeer row = repository.findByPeerUuid(uuid).orElseGet(TunnelPeer::new);
        row.setPeerUuid(uuid);
        row.setAutoConnect(autoConnect);
        repository.save(row);
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new IllegalArgumentException("Connection not found");
        }
        repository.deleteById(id);
    }
}
