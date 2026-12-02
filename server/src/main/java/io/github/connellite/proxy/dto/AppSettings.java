package io.github.connellite.proxy.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * In-memory view of application settings loaded from the {@code config} key/value table.
 */
@Getter
@Setter
public class AppSettings {

    private boolean httpEnabled = false;

    private String httpBindHost = "0.0.0.0";

    private int httpPort = 3128;

    private boolean httpsEnabled = false;

    private String httpsBindHost = "0.0.0.0";

    private int httpsPort = 3129;

    /** Hostname/IP clients use for the HTTPS proxy. */
    private String httpsServerName;

    /** PEM certificate chain (inline), mutually exclusive with {@link #httpsCertificatePath}. */
    private String httpsCertificateChain;

    /** Path to PEM certificate chain file. */
    private String httpsCertificatePath;

    /** PEM private key (inline), mutually exclusive with {@link #httpsPrivateKeyPath}. */
    private String httpsPrivateKey;

    /** Path to PEM private key file. */
    private String httpsPrivateKeyPath;

    /** When true, a certificate is ordered from the ACME directory instead of a pasted PEM. */
    private boolean acmeEnabled = false;

    /** Optional contact email sent to the ACME server as {@code mailto:}. */
    private String acmeContactEmail;

    /** ACME directory URL. Empty means Let's Encrypt production. */
    private String acmeDirectoryUrl;

    /** Operator accepted the terms published by the directory. */
    private boolean acmeTermsAccepted = false;

    /** Address the short-lived HTTP-01 listener binds. The port is always 80. */
    private String acmeHttpBindHost = "0.0.0.0";

    /** Order again when the certificate expires within this many days. */
    private int acmeRenewWithinDays = 30;

    /** Account location at the current directory. Not shown in the admin UI. */
    private String acmeAccountUrl;

    private boolean socksEnabled = false;

    private String socksBindHost = "0.0.0.0";

    private int socksPort = 1080;

    private boolean httpAuthRequired = false;

    private boolean httpsAuthRequired = false;

    private boolean socksAuthRequired = false;

    /** When true, SOCKS5 accepts UDP ASSOCIATE in addition to TCP CONNECT. */
    private boolean socksUdpEnabled = false;

    /** SSH tunnel / port-forward listener (Apache Mina SSHD). Password and user public keys via ProxyUser. */
    private boolean sshEnabled = false;

    private String sshBindHost = "0.0.0.0";

    private int sshPort = 2222;

    private boolean relayDnsEnabled = false;

    private String relayDnsBindHost = "0.0.0.0";

    private int relayDnsPort = 53;

    private boolean relayTcpEnabled = false;

    private String relayTcpBindHost = "0.0.0.0";

    private int relayTcpPort = 443;

    /** When true, new TCP relay connections use the selected upstream proxy if one is set. */
    private boolean relayTcpUseUpstream = false;

    private boolean relayDohEnabled = false;

    private String relayDohBindHost = "0.0.0.0";

    private int relayDohPort = 8443;

    private boolean relayDoqEnabled = false;

    private String relayDoqBindHost = "0.0.0.0";

    private int relayDoqPort = 853;

    private boolean relayDotEnabled = false;

    private String relayDotBindHost = "0.0.0.0";

    private int relayDotPort = 853;

    private boolean relayDoh3Enabled = false;

    private String relayDoh3BindHost = "0.0.0.0";

    private int relayDoh3Port = 443;

    /** Address DNS returns for relay-mode names. Empty until the operator saves one. */
    private String relayAdvertisedAddress;

    private String relayUpstreamResolver = "1.1.1.1:53";

    /**
     * IP TTL / IPv6 hop limit on sockets this proxy opens toward the internet or an upstream.
     * {@code 0} = OS default (no override).
     */
    private int outboundTtl = 0;

    /** Cut the site's first ClientHello after the handshake with an HTTP or SOCKS5 upstream. */
    private boolean clientHelloSplitTunnelEnabled = false;

    /** {@code ClientHelloSplitMode} name for the tunnel cut. */
    private String clientHelloSplitTunnelMode = "FIXED";

    /** Offset inside the record fragment for the tunnel fixed mode, 1–1500. */
    private int clientHelloSplitTunnelPosition = 1;

    /** Cut this proxy's ClientHello to an HTTPS upstream. */
    private boolean clientHelloSplitUpstreamEnabled = false;

    /** {@code ClientHelloSplitMode} name for the upstream handshake cut. */
    private String clientHelloSplitUpstreamMode = "FIXED";

    /** Offset inside the record fragment for the upstream handshake fixed mode, 1–1500. */
    private int clientHelloSplitUpstreamPosition = 1;

    /** Extra space, {@code hoSt}, no space after the colon and mixed-case value in plain HTTP to an upstream. */
    private boolean httpHeaderMangleEnabled = false;

    /** When false, wrong admin-UI passwords are not counted and a temporary lock does not block sign-in. */
    private boolean adminUiLockoutEnabled = true;

    /** Wrong admin-UI passwords before a temporary lock. */
    private int adminUiLockoutMaxAttempts = 5;

    /** How long a temporary admin-UI lock lasts. */
    private int adminUiLockoutMinutes = 15;

    private long bytesUpTotal = 0;

    private long bytesDownTotal = 0;
}
