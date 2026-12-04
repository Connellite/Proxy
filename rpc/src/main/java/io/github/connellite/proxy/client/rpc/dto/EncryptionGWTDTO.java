package io.github.connellite.proxy.client.rpc.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import com.google.gwt.user.client.rpc.IsSerializable;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class EncryptionGWTDTO implements IsSerializable, PemMaterialGWT, SelfSignedSubjectGWT {

    private boolean httpsEnabled;
    private boolean httpsAuthRequired;
    private String httpsBindHost;
    private String serverName;
    private String certificateChain;
    private String certificatePath;
    private String privateKey;
    private String privateKeyPath;
    private int httpsPort;
    private boolean privateKeySaved;
    private boolean httpsRunning;
    private String lastError;
    private TlsStatusGWTDTO tlsStatus;
    /** Local bind choices: 0.0.0.0, 127.0.0.1, and current machine IPv4 addresses. */
    private List<String> bindHostOptions = new ArrayList<>();
    private boolean acmeEnabled;
    private String acmeContactEmail;
    private String acmeDirectoryUrl;
    private boolean acmeTermsAccepted;
    private String acmeHttpBindHost;
    private int acmeRenewWithinDays;
    /** The server generates a self-signed certificate for the server name. Excludes ACME. */
    private boolean selfSignedEnabled;
    private String subjectCountry;
    private String subjectState;
    private String subjectLocality;
    private String subjectOrganization;
    private String subjectUnit;
    private String subjectEmail;
    /** True while an order is running in this process. Not stored. */
    private boolean acmeOrdering;
}
