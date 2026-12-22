package io.github.connellite.proxy.client.rpc.dto;

import com.google.gwt.user.client.rpc.IsSerializable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** One published site: the table row and the form the Sites tab saves. */
@Getter
@Setter
@NoArgsConstructor
public class SiteRowGWTDTO implements IsSerializable, PemMaterialGWT, SelfSignedSubjectGWT {

    private Long id;
    private String name;
    private String upstreamHost;
    private String upstreamPort;
    private boolean proxyRedirect;
    private boolean enabled;
    private SiteCertificateSourceGWT certificateSource;
    private String certificateChain;
    private String certificatePath;
    /** Never filled by the server. */
    private String privateKey;
    private String privateKeyPath;
    private boolean privateKeySaved;
    private String subjectCountry;
    private String subjectState;
    private String subjectLocality;
    private String subjectOrganization;
    private String subjectUnit;
    private String subjectEmail;
    /** Read only: the current certificate as the listener sees it. */
    private TlsStatusGWTDTO tlsStatus;
    /** Read only: an ACME order for this site is queued or running. */
    private boolean acmeOrdering;
    /** Read only: why the last ACME order failed. */
    private String acmeError;
    private List<String> allows = new ArrayList<>();
    private List<SiteHeaderRowGWTDTO> headers = new ArrayList<>();
}
