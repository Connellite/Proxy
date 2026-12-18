package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings for sockets this proxy opens to the internet or an upstream. Saved without restarting listeners.
 */
@Getter
@Setter
@NoArgsConstructor
public class OutboundSettingsGWTDTO implements IsSerializable {

    /** 0 = OS default; 1–255 = set IP TTL on proxy outbound sockets. */
    private int outboundTtl;
    /** OS interface name. Empty follows the system route. */
    private String outboundInterface = "";
    /** Names are resolved by a DNS query sent on {@link #outboundInterface}. */
    private boolean outboundInterfaceDns;
    /** IP literal of that DNS server. */
    private String outboundInterfaceDnsServer = "1.1.1.1";
    /** Up non-loopback adapters, plus a saved name that is currently down. */
    private List<String> interfaceNames = new ArrayList<>();
    /** Display labels aligned with {@link #interfaceNames}. */
    private List<String> interfaceLabels = new ArrayList<>();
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
