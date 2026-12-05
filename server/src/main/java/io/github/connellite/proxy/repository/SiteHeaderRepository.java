package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.SiteHeader;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SiteHeaderRepository extends JpaRepository<SiteHeader, Long> {

    List<SiteHeader> findAllByRoute_IdOrderByIdAsc(Long routeId);

    void deleteByRoute_Id(Long routeId);
}
