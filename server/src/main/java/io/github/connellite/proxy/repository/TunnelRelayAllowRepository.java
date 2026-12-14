package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.TunnelRelayAllow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TunnelRelayAllowRepository extends JpaRepository<TunnelRelayAllow, Long> {

    List<TunnelRelayAllow> findAllByOrderByCidrAsc();

    boolean existsByCidr(String cidr);
}
