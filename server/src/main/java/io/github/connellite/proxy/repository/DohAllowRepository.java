package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.DohAllow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DohAllowRepository extends JpaRepository<DohAllow, Long> {

    List<DohAllow> findAllByOrderByCidrAsc();

    boolean existsByCidr(String cidr);
}
