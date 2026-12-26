package io.github.connellite.proxy.model;

#if SPRING_BOOT_4
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
#else
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;
import org.hibernate.annotations.Type;
#endif
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "CONFIG")
public class ConfigEntry {

    public static final String HTTP_ENABLED = "http_enabled";
    public static final String HTTP_BIND_HOST = "http_bind_host";
    public static final String HTTP_PORT = "http_port";
    public static final String HTTPS_ENABLED = "https_enabled";
    public static final String HTTPS_BIND_HOST = "https_bind_host";
    public static final String HTTPS_PORT = "https_port";
    public static final String HTTPS_SERVER_NAME = "https_server_name";
    public static final String HTTPS_CERTIFICATE_CHAIN = "https_certificate_chain";
    public static final String HTTPS_CERTIFICATE_PATH = "https_certificate_path";
    public static final String HTTPS_PRIVATE_KEY = "https_private_key";
    public static final String HTTPS_PRIVATE_KEY_PATH = "https_private_key_path";
    public static final String ACME_ENABLED = "acme_enabled";
    public static final String ACME_CONTACT_EMAIL = "acme_contact_email";
    public static final String ACME_DIRECTORY_URL = "acme_directory_url";
    public static final String ACME_TERMS_ACCEPTED = "acme_terms_accepted";
    public static final String ACME_HTTP_BIND_HOST = "acme_http_bind_host";
    public static final String ACME_RENEW_WITHIN_DAYS = "acme_renew_within_days";
    public static final String ACME_ACCOUNT_URL = "acme_account_url";
    public static final String SELF_SIGNED_ENABLED = "self_signed_enabled";
    public static final String SELF_SIGNED_COUNTRY = "self_signed_country";
    public static final String SELF_SIGNED_STATE = "self_signed_state";
    public static final String SELF_SIGNED_LOCALITY = "self_signed_locality";
    public static final String SELF_SIGNED_ORGANIZATION = "self_signed_organization";
    public static final String SELF_SIGNED_UNIT = "self_signed_unit";
    public static final String SELF_SIGNED_EMAIL = "self_signed_email";
    public static final String SOCKS_ENABLED = "socks_enabled";
    public static final String SOCKS_BIND_HOST = "socks_bind_host";
    public static final String SOCKS_PORT = "socks_port";
    public static final String HTTP_AUTH_REQUIRED = "http_auth_required";
    public static final String HTTPS_AUTH_REQUIRED = "https_auth_required";
    public static final String SOCKS_AUTH_REQUIRED = "socks_auth_required";
    public static final String SOCKS_UDP_ENABLED = "socks_udp_enabled";
    public static final String SSH_ENABLED = "ssh_enabled";
    public static final String SSH_BIND_HOST = "ssh_bind_host";
    public static final String SSH_PORT = "ssh_port";
    public static final String SSH_AUTH_MODE = "ssh_auth_mode";
    public static final String WEB_PROXY_ENABLED = "web_proxy_enabled";
    public static final String WEB_PROXY_HTTP_TEST_MODE = "web_proxy_http_test_mode";
    public static final String WEB_PROXY_BIND_HOST = "web_proxy_bind_host";
    public static final String WEB_PROXY_PORT = "web_proxy_port";
    public static final String WEB_PROXY_SERVER_NAME = "web_proxy_server_name";
    public static final String WEB_PROXY_CUSTOM_CERTIFICATE = "web_proxy_custom_certificate";
    public static final String WEB_PROXY_CERTIFICATE_CHAIN = "web_proxy_certificate_chain";
    public static final String WEB_PROXY_PRIVATE_KEY = "web_proxy_private_key";
    public static final String WEB_PROXY_WISP_TLS_ENABLED = "web_proxy_wisp_tls_enabled";
    public static final String KRB_REALM = "krb_realm";
    public static final String KRB_SERVICE_PRINCIPAL = "krb_service_principal";
    public static final String KRB_KEYTAB_PATH = "krb_keytab_path";
    public static final String LDAP_URL = "ldap_url";
    public static final String LDAP_BASE_DN = "ldap_base_dn";
    public static final String LDAP_ANONYMOUS = "ldap_anonymous";
    public static final String LDAP_BIND_DN = "ldap_bind_dn";
    public static final String LDAP_BIND_PASSWORD = "ldap_bind_password";
    public static final String LDAP_START_TLS = "ldap_start_tls";
    public static final String LDAP_GROUP_FILTER = "ldap_group_filter";
    public static final String LDAP_USER_GROUPS_FILTER = "ldap_user_groups_filter";
    public static final String LDAP_GROUP_BY_NAME_FILTER = "ldap_group_by_name_filter";
    public static final String LDAP_USER_FILTER = "ldap_user_filter";
    public static final String LDAP_EXTERNAL_ID_ATTRIBUTE = "ldap_external_id_attribute";
    public static final String LDAP_EXTERNAL_ID_BINARY = "ldap_external_id_binary";
    public static final String LDAP_USERNAME_ATTRIBUTE = "ldap_username_attribute";
    public static final String LDAP_STRIP_REALM = "ldap_strip_realm";
    public static final String RELAY_DNS_ENABLED = "relay_dns_enabled";
    public static final String RELAY_DNS_BIND_HOST = "relay_dns_bind_host";
    public static final String RELAY_DNS_PORT = "relay_dns_port";
    public static final String RELAY_TCP_ENABLED = "relay_tcp_enabled";
    public static final String RELAY_TCP_BIND_HOST = "relay_tcp_bind_host";
    public static final String RELAY_TCP_PORT = "relay_tcp_port";
    public static final String RELAY_TCP_USE_UPSTREAM = "relay_tcp_use_upstream";
    public static final String RELAY_DOH_ENABLED = "relay_doh_enabled";
    public static final String RELAY_DOH_BIND_HOST = "relay_doh_bind_host";
    public static final String RELAY_DOH_PORT = "relay_doh_port";
    public static final String RELAY_DOQ_ENABLED = "relay_doq_enabled";
    public static final String RELAY_DOQ_BIND_HOST = "relay_doq_bind_host";
    public static final String RELAY_DOQ_PORT = "relay_doq_port";
    public static final String RELAY_DOT_ENABLED = "relay_dot_enabled";
    public static final String RELAY_DOT_BIND_HOST = "relay_dot_bind_host";
    public static final String RELAY_DOT_PORT = "relay_dot_port";
    public static final String RELAY_DOH3_ENABLED = "relay_doh3_enabled";
    public static final String RELAY_DOH3_BIND_HOST = "relay_doh3_bind_host";
    public static final String RELAY_DOH3_PORT = "relay_doh3_port";
    public static final String RELAY_ADVERTISED_ADDRESS = "relay_advertised_address";
    public static final String RELAY_UPSTREAM_RESOLVER = "relay_upstream_resolver";
    public static final String SITE_ENABLED = "site_enabled";
    public static final String SITE_BIND_HOST = "site_bind_host";
    public static final String SITE_PORT = "site_port";
    /** Outbound IP TTL (0 = OS default, 1–255 = override on proxy→direct/upstream sockets). */
    public static final String OUTBOUND_TTL = "outbound_ttl";
    /** OS interface name for outbound sockets. Empty follows the system route. */
    public static final String OUTBOUND_INTERFACE = "outbound_interface";
    /** When true, names are resolved by a DNS query sent on {@link #OUTBOUND_INTERFACE}. */
    public static final String OUTBOUND_INTERFACE_DNS = "outbound_interface_dns";
    /** IP literal of the DNS server used when {@link #OUTBOUND_INTERFACE_DNS} is set. */
    public static final String OUTBOUND_INTERFACE_DNS_SERVER = "outbound_interface_dns_server";
    public static final String CLIENT_HELLO_SPLIT_TUNNEL_ENABLED = "client_hello_split_tunnel_enabled";
    public static final String CLIENT_HELLO_SPLIT_TUNNEL_MODE = "client_hello_split_tunnel_mode";
    public static final String CLIENT_HELLO_SPLIT_TUNNEL_POSITION = "client_hello_split_tunnel_position";
    public static final String CLIENT_HELLO_SPLIT_UPSTREAM_ENABLED = "client_hello_split_upstream_enabled";
    public static final String CLIENT_HELLO_SPLIT_UPSTREAM_MODE = "client_hello_split_upstream_mode";
    public static final String CLIENT_HELLO_SPLIT_UPSTREAM_POSITION = "client_hello_split_upstream_position";
    public static final String HTTP_HEADER_MANGLE_ENABLED = "http_header_mangle_enabled";
    public static final String ADMIN_UI_LOCKOUT_ENABLED = "admin_ui_lockout_enabled";
    public static final String ADMIN_UI_LOCKOUT_MAX_ATTEMPTS = "admin_ui_lockout_max_attempts";
    public static final String ADMIN_UI_LOCKOUT_MINUTES = "admin_ui_lockout_minutes";
    /** OS interface name shown on the dashboard network ring. Empty until the operator picks one. */
    public static final String NETWORK_INTERFACE = "network_interface";
    public static final String BYTES_UP_TOTAL = "bytes_up_total";
    public static final String BYTES_DOWN_TOTAL = "bytes_down_total";
    /** When true, addresses outside the proxy allow list receive the decoy site. */
    public static final String DECOY_ENABLED = "decoy_enabled";
    /** Title of the decoy home page. Empty uses the first Markdown heading, then Home. */
    public static final String DECOY_TITLE = "decoy_title";
    public static final String TUNNEL_RELAY_ENABLED = "tunnel_relay_enabled";
    public static final String TUNNEL_RELAY_BIND_HOST = "tunnel_relay_bind_host";
    public static final String TUNNEL_RELAY_PORT = "tunnel_relay_port";
    public static final String TUNNEL_CLIENT_ENABLED = "tunnel_client_enabled";
    public static final String TUNNEL_CLIENT_SERVER = "tunnel_client_server";
    public static final String TUNNEL_CLIENT_TOKEN = "tunnel_client_token";
    public static final String TUNNEL_CLIENT_FINGERPRINT = "tunnel_client_fingerprint";
    public static final String TUNNEL_STATION_UUID = "tunnel_station_uuid";
    public static final String TUNNEL_STATION_PASSWORD = "tunnel_station_password";
    public static final String TUNNEL_CLIPBOARD_ENABLED = "tunnel_clipboard_enabled";

    @Id
    @Column(name = "CFG_KEY", nullable = false, length = 256)
    private String key;

    @Lob
#if SPRING_BOOT_4
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
#else
    @Type(type = "org.hibernate.type.TextType")
#endif
    @Column(name = "CFG_VALUE")
    private String value;

    public ConfigEntry(String key, String value) {
        this.key = key;
        this.value = value;
    }
}
