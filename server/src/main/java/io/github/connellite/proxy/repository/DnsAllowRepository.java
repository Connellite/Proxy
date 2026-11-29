package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.DnsAllow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DnsAllowRepository extends JpaRepository<DnsAllow, Long> {

    List<DnsAllow> findAllByOrderByCidrAsc();

    boolean existsByCidr(String cidr);
}
