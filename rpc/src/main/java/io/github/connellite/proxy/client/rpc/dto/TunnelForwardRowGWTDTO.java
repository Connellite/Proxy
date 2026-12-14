package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class TunnelForwardRowGWTDTO implements IsSerializable {

    private Long id;
    private String label;
    private String listenHost;
    private int listenPort;
    private String targetHost;
    private int targetPort;
    /** How to open this forward while this station is listening. Empty otherwise. */
    private String connect;
}
