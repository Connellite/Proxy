package io.github.connellite.proxy.dto;

import io.github.connellite.proxy.model.ProxyUser;

import java.util.Objects;
import java.util.Set;

public record AuthenticatedSession(
        String userId,
        String username,
        long trafficLimitBytes,
        long speedLimitUpBps,
        long speedLimitDownBps,
        Set<String> groupExternalNames
) {

    public AuthenticatedSession {
        groupExternalNames = Set.copyOf(groupExternalNames);
    }

    public AuthenticatedSession(ProxyUser user) {
        this(user, Set.of());
    }

    public AuthenticatedSession(ProxyUser user, Set<String> groupExternalNames) {
        this(
                Objects.requireNonNull(user.getId(), "userId"),
                user.getId(),
                user.getTrafficLimitBytes(),
                user.getSpeedLimitUpBps(),
                user.getSpeedLimitDownBps(),
                groupExternalNames
        );
    }

    public boolean hasSpeedLimit() {
        return speedLimitUpBps >= 0 || speedLimitDownBps >= 0;
    }
}
