package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.TunnelStation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TunnelStationRepository extends JpaRepository<TunnelStation, String> {

    List<TunnelStation> findAllByOrderByLastSeenDesc();
}
