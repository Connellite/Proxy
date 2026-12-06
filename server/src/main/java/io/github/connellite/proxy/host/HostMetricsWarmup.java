package io.github.connellite.proxy.host;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Starts the host-metrics warmup through the Spring proxy, so {@code @Async} actually leaves the startup thread.
 */
@Component
@RequiredArgsConstructor
public class HostMetricsWarmup implements ApplicationRunner {

    private final SystemMetricsService systemMetricsService;

    @Override
    public void run(ApplicationArguments args) {
        systemMetricsService.warm();
    }
}
