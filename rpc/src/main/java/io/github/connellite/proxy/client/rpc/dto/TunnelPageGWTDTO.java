package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class TunnelPageGWTDTO implements IsSerializable {

    private boolean relayEnabled;
    private String relayBindHost;
    private int relayPort;
    private List<String> bindHostOptions = new ArrayList<>();
    private List<TunnelTokenRowGWTDTO> tokens = new ArrayList<>();
    private String fingerprint;
    private boolean relayRunning;
    private List<RelayAllowRowGWTDTO> allows = new ArrayList<>();
    private List<TunnelStationRowGWTDTO> stations = new ArrayList<>();

    private String stationUuid;
    private String stationPassword;
    private boolean clientEnabled;
    private boolean clipboardEnabled;
    private String clientServer;
    private String clientToken;
    private String clientFingerprint;
    private List<TunnelForwardRowGWTDTO> forwards = new ArrayList<>();
    private List<RelayAllowRowGWTDTO> dialAllows = new ArrayList<>();
    private boolean clientConnected;
    private boolean clientRefused;
    private String incomingPeer;
    private List<TunnelPeerRowGWTDTO> peers = new ArrayList<>();
}
