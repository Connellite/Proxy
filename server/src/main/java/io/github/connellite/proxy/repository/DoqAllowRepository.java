package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.DoqAllow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DoqAllowRepository extends JpaRepository<DoqAllow, Long> {

    List<DoqAllow> findAllByOrderByCidrAsc();

    boolean existsByCidr(String cidr);
}
