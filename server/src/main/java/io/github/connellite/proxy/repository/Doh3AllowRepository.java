package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.Doh3Allow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface Doh3AllowRepository extends JpaRepository<Doh3Allow, Long> {

    List<Doh3Allow> findAllByOrderByCidrAsc();

    boolean existsByCidr(String cidr);
}
