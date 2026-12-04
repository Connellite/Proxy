package io.github.connellite.proxy.client.rpc.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import com.google.gwt.user.client.rpc.IsSerializable;

@Getter
@Setter
@NoArgsConstructor
public class UserFormGWTDTO implements IsSerializable {

    private String id;
    /** AD objectSid of a domain account. Read-only in the form. */
    private String externalName;
    private String password;
    private String expiresAt;
    private boolean enabled;
    private boolean locked;
    private boolean roleAdmin;
    private boolean roleUser;
    private boolean bootstrapAdmin;
    private int maxConnections;
    private long trafficLimitBytes = -1;
    private long speedLimitUpBps = -1;
    private long speedLimitDownBps = -1;
    private boolean creating;
}
