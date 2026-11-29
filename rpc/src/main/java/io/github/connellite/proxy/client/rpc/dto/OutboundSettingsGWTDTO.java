package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Settings for sockets this proxy opens to the internet or an upstream. Saved without restarting listeners.
 */
@Getter
@Setter
@NoArgsConstructor
public class OutboundSettingsGWTDTO implements IsSerializable {

    /** 0 = OS default; 1–255 = set IP TTL on proxy outbound sockets. */
    private int outboundTtl;
    /** Site ClientHello after the handshake with an HTTP or SOCKS5 upstream. */
    private boolean clientHelloSplitTunnelEnabled;
    private ClientHelloSplitModeGWT clientHelloSplitTunnelMode = ClientHelloSplitModeGWT.FIXED;
    /** 1–1500, used by {@link ClientHelloSplitModeGWT#FIXED}. */
    private int clientHelloSplitTunnelPosition = 1;
    /** This proxy's ClientHello to an HTTPS upstream. */
    private boolean clientHelloSplitUpstreamEnabled;
    private ClientHelloSplitModeGWT clientHelloSplitUpstreamMode = ClientHelloSplitModeGWT.FIXED;
    /** 1–1500, used by {@link ClientHelloSplitModeGWT#FIXED}. */
    private int clientHelloSplitUpstreamPosition = 1;
    private boolean httpHeaderMangleEnabled;
}
