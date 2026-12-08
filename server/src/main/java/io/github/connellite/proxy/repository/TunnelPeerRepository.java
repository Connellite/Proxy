package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.TunnelPeer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TunnelPeerRepository extends JpaRepository<TunnelPeer, Long> {

    List<TunnelPeer> findAllByOrderByIdAsc();

    Optional<TunnelPeer> findByPeerUuid(String peerUuid);

    List<TunnelPeer> findByAutoConnectTrue();
}
