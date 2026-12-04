package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** Sites tab: the listener, the sites, and the headers a new site starts with. */
@Getter
@Setter
@NoArgsConstructor
public class SitesPageGWTDTO implements IsSerializable {

    private boolean enabled;
    private String bindHost;
    private int port;
    private boolean running;
    private List<String> bindHostOptions = new ArrayList<>();
    /** False until the ACME terms are accepted on the Encryption page. */
    private boolean acmeTermsAccepted;
    private List<SiteRowGWTDTO> sites = new ArrayList<>();
    private List<SiteHeaderRowGWTDTO> defaultHeaders = new ArrayList<>();
}
