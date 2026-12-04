package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.ProxyGroup;
#if SPRING_BOOT_3
import jakarta.persistence.QueryHint;
#else
import javax.persistence.QueryHint;
#endif
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.QueryHints;

import java.util.List;
import java.util.Optional;

public interface ProxyGroupRepository extends JpaRepository<ProxyGroup, Long> {

    Optional<ProxyGroup> findByExternalNameIgnoreCase(String externalName);

    List<ProxyGroup> findAllByOrderByNameAsc();

    @QueryHints(@QueryHint(name = "org.hibernate.cacheable", value = "true"))
    List<ProxyGroup> findBySshAccessTrue();

    @QueryHints(@QueryHint(name = "org.hibernate.cacheable", value = "true"))
    List<ProxyGroup> findByUiAccessTrue();
}
