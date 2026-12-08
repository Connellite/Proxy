package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.TunnelRelayToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TunnelRelayTokenRepository extends JpaRepository<TunnelRelayToken, Long> {

    List<TunnelRelayToken> findAllByOrderByIdAsc();
}
