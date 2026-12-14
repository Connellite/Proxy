package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.TunnelDialAllow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TunnelDialAllowRepository extends JpaRepository<TunnelDialAllow, Long> {

    List<TunnelDialAllow> findAllByOrderByCidrAsc();

    boolean existsByCidr(String cidr);
}
