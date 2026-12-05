package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.SiteCertificate;
import io.github.connellite.proxy.model.SiteCertificateSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SiteCertificateRepository extends JpaRepository<SiteCertificate, Long> {

    Optional<SiteCertificate> findByRoute_Id(Long routeId);

    @Query("select c.route.id from SiteCertificate c where c.source = :source")
    List<Long> findRouteIdsBySource(@Param("source") SiteCertificateSource source);

    void deleteByRoute_Id(Long routeId);
}
