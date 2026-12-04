package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.SiteAllow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SiteAllowRepository extends JpaRepository<SiteAllow, Long> {

    List<SiteAllow> findAllByRoute_IdOrderByCidrAsc(Long routeId);

    void deleteByRoute_Id(Long routeId);
}
