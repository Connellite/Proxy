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

    /** When true, the server generates a self-signed certificate for the server name. Excludes ACME. */
    private boolean selfSignedEnabled = false;

    /** Optional subject fields of the self-signed certificate; the common name is the server name. */
    private String selfSignedCountry;

    private String selfSignedState;

    private String selfSignedLocality;

    private String selfSignedOrganization;

    private String selfSignedUnit;

    private String selfSignedEmail;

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

    private boolean webProxyEnabled;

    private boolean webProxyHttpTestMode;

    private String webProxyBindHost = "127.0.0.1";

    private int webProxyPort = 8443;

    private String webProxyServerName;

    private boolean webProxyCustomCertificate;

    private String webProxyCertificateChain;

    private String webProxyPrivateKey;

    private boolean webProxyWispTlsEnabled;

    /** {@code SshAuthMode} name: LOCAL, AD (Kerberos only) or MIX. */
    private String sshAuthMode = "LOCAL";

    /** Kerberos realm, e.g. {@code CORP.EXAMPLE}. Principals from other realms are rejected. */
    private String krbRealm;

    /** Acceptor principal in the keytab, e.g. {@code host/proxy.corp.example}. */
    private String krbServicePrincipal;

    private String krbKeytabPath;

    /** {@code ldap://dc.corp.example:389} or {@code ldaps://…:636}. */
    private String ldapUrl;

    private String ldapBaseDn;

    private boolean ldapAnonymous = false;

    private String ldapBindDn;

    private String ldapBindPassword;

    private boolean ldapStartTls = false;

    /** Lists groups for the import dialog. */
    private String ldapGroupFilter = "(&(objectClass=group))";

    /** Groups of one user; {@code {0}} is the user's DN. The matching rule follows nested groups. */
    private String ldapUserGroupsFilter = "(&(objectClass=group)(member:1.2.840.113556.1.4.1941:={0}))";

    /** One group by name; {@code {0}} is the group cn. Used to verify a group on import. */
    private String ldapGroupByNameFilter = "(&(objectClass=group)(cn={0}))";

    /** One user; {@code {0}} is the login taken from the Kerberos principal. */
    private String ldapUserFilter = "(|(userPrincipalName={0})(sAMAccountName={0}))";

    private String ldapExternalIdAttribute = "objectSid";

    /** The external id attribute holds a binary SID that is stored as {@code S-1-…}. */
    private boolean ldapExternalIdBinary = true;

    private String ldapUsernameAttribute = "sAMAccountName";

    /** Search users by {@code alice} instead of {@code alice@CORP.EXAMPLE}. */
    private boolean ldapStripRealm = true;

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

    /** Listener for published sites: TLS with each name's certificate, then HTTP to the upstream. */
    private boolean siteEnabled = false;

    private String siteBindHost = "0.0.0.0";

    private int sitePort = 443;

    /**
     * IP TTL / IPv6 hop limit on sockets this proxy opens toward the internet or an upstream.
     * {@code 0} = OS default (no override).
     */
    private int outboundTtl = 0;

    /**
     * OS interface name for outbound sockets. Empty follows the system route, including a VPN.
     */
    private String outboundInterface = "";

    /** Resolve names with a DNS query sent on {@link #outboundInterface}. */
    private boolean outboundInterfaceDns = false;

    /** IP literal queried when {@link #outboundInterfaceDns} is set. */
    private String outboundInterfaceDnsServer = "1.1.1.1";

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

    /** Addresses outside the proxy allow list receive the decoy site. */
    private boolean decoyEnabled = false;

    /** Title of the decoy home page. Empty uses the first Markdown heading, then Home. */
    private String decoyTitle;

    private boolean tunnelRelayEnabled = false;

    private String tunnelRelayBindHost = "0.0.0.0";

    private int tunnelRelayPort = 7000;

    private boolean tunnelClientEnabled = false;

    /** {@code host:port} of the relay. */
    private String tunnelClientServer = "";

    private String tunnelClientToken = "";

    /** SHA-256 fingerprint of the relay certificate, colon-separated hex. */
    private String tunnelClientFingerprint = "";

    /** This installation's station code. Assigned once. */
    private String tunnelStationUuid = "";

    /** Password another station must present to connect here. Assigned once, then changeable. */
    private String tunnelStationPassword = "";

    /** When true, this station offers its clipboard across the bridge. Default off. */
    private boolean tunnelClipboardEnabled = false;
}
