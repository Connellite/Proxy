package io.github.connellite.proxy.repository;

import io.github.connellite.proxy.model.HttpRequestHeader;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HttpRequestHeaderRepository extends JpaRepository<HttpRequestHeader, Long> {

    List<HttpRequestHeader> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    Optional<HttpRequestHeader> findByNameIgnoreCase(String name);
}
