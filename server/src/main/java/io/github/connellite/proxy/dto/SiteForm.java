package io.github.connellite.proxy.dto;

import io.github.connellite.proxy.model.SiteCertificateSource;
import io.github.connellite.proxy.site.SiteHeaders;
import io.github.connellite.proxy.tls.SelfSignedSubject;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** One published site as the Sites tab saves it: route, certificate, networks and headers together. */
@Getter
@Setter
public class SiteForm {

    private Long id;
    private String name;
    private String upstreamHost;
    private Integer upstreamPort;
    private boolean proxyRedirect;
    private boolean enabled = true;
    private SiteCertificateSource certificateSource = SiteCertificateSource.MANUAL;
    private String certificateChain;
    private String certificatePath;
    /** Blank with {@link #privateKeySaved} keeps the stored key. */
    private String privateKey;
    private String privateKeyPath;
    private boolean privateKeySaved;
    /** Used when the source is self-signed. */
    private SelfSignedSubject subject = SelfSignedSubject.EMPTY;
    private List<String> allows = new ArrayList<>();
    private List<SiteHeaders.Rule> headers = new ArrayList<>();
}
