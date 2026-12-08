package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class TunnelPeerRowGWTDTO implements IsSerializable {

    private Long id;
    private String uuid;
    private boolean autoConnect;
    private String state;
}
