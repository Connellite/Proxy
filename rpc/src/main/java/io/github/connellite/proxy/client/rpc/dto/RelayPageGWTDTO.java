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
public class RelayPageGWTDTO implements IsSerializable {

    private boolean dnsEnabled;
    private String dnsBindHost;
    private int dnsPort;
    private boolean tcpEnabled;
    private String tcpBindHost;
    private int tcpPort;
    private boolean tcpUseUpstream;
    private boolean dohEnabled;
    private String dohBindHost;
    private int dohPort;
    private boolean doh3Enabled;
    private String doh3BindHost;
    private int doh3Port;
    private boolean dotEnabled;
    private String dotBindHost;
    private int dotPort;
    private boolean doqEnabled;
    private String doqBindHost;
    private int doqPort;
    /** Address returned for relay-mode names. */
    private String advertisedAddress;
    private String upstreamResolver;
    private List<String> bindHostOptions = new ArrayList<>();
    private List<RelayAllowRowGWTDTO> dnsAllows = new ArrayList<>();
    private List<RelayAllowRowGWTDTO> dohAllows = new ArrayList<>();
    private List<RelayAllowRowGWTDTO> doh3Allows = new ArrayList<>();
    private List<RelayAllowRowGWTDTO> dotAllows = new ArrayList<>();
    private List<RelayAllowRowGWTDTO> doqAllows = new ArrayList<>();
    private List<RelayAllowRowGWTDTO> tcpAllows = new ArrayList<>();
    private List<RelayRouteRowGWTDTO> routes = new ArrayList<>();
}
