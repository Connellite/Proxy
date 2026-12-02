package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserRowGWTDTO implements IsSerializable {

    private String id;
    /** AD objectSid of a domain account; empty for local accounts. */
    private String externalName;
    private boolean enabled;
    private boolean usable;
    private boolean expired;
    private boolean roleAdmin;
    private boolean roleUser;
    private boolean bootstrapAdmin;
    private int maxConnections;
    private long trafficLimitBytes = -1;
    private long speedLimitUpBps = -1;
    private long speedLimitDownBps = -1;
    private String expiresAt;
    private long bytesUp;
    private long bytesDown;
    private int activeConnections;
    private long upBps;
    private long downBps;
    private String lastUsedAt;
    private boolean trafficLimitExceeded;
}
