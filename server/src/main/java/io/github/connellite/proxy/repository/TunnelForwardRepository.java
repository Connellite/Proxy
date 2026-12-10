package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.TunnelForward;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TunnelForwardRepository extends JpaRepository<TunnelForward, Long> {

    List<TunnelForward> findAllByOrderByListenPortAsc();

    boolean existsByListenPort(int listenPort);
}
