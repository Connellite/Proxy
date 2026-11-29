package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.DotAllow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DotAllowRepository extends JpaRepository<DotAllow, Long> {

    List<DotAllow> findAllByOrderByCidrAsc();

    boolean existsByCidr(String cidr);
}
