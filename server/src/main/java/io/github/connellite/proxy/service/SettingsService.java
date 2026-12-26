package io.github.connellite.proxy.service;

import io.github.connellite.proxy.config.ProxyProperties;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.mapper.AppSettingsMapper;
import io.github.connellite.proxy.model.ConfigEntry;
import io.github.connellite.proxy.directory.AdLdapClient;
import io.github.connellite.proxy.proxy.outbound.settings.OutboundInterfaceSettings;
import io.github.connellite.proxy.proxy.outbound.tls.ClientHelloSplitMode;
import io.github.connellite.proxy.proxy.outbound.tls.TlsRecordSplitter;
import io.github.connellite.proxy.proxy.ssh.SshAuthMode;
import io.github.connellite.proxy.repository.ConfigRepository;
import io.github.connellite.proxy.util.ParseUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SettingsService {

    private final ConfigRepository repository;
    private final ProxyProperties properties;
    private final AppSettingsMapper appSettingsMapper;
    private final AdLdapClient ldapClient;

    /** Last committed settings; {@code null} until loaded or after a save. */
    private volatile AppSettings cached;
    /** Bumped after each save so a load that read the old rows does not repopulate the cache. */
    private volatile long generation;

    /**
     * Returns a copy of the cached settings. Netty event loops call this for every connection,
     * so only a cache miss reaches the database. Byte totals are not kept current here;
     * {@link TrafficStatsService} reads them from the repository.
     */
    public AppSettings get() {
        AppSettings current = cached;
        if (current == null) {
            long loadedGeneration = generation;
            current = load();
            store(loadedGeneration, current);
        }
        return appSettingsMapper.copy(current);
    }

    @Transactional
    public AppSettings save(AppSettings settings) {
        Map<String, String> existing = toMap(repository.findAll());
        // Do not clobber lifetime traffic flushed concurrently.
        if (existing.containsKey(ConfigEntry.BYTES_UP_TOTAL)) {
            settings.setBytesUpTotal(ParseUtils.parseLong(existing.get(ConfigEntry.BYTES_UP_TOTAL), settings.getBytesUpTotal()));
        }
        if (existing.containsKey(ConfigEntry.BYTES_DOWN_TOTAL)) {
            settings.setBytesDownTotal(ParseUtils.parseLong(existing.get(ConfigEntry.BYTES_DOWN_TOTAL), settings.getBytesDownTotal()));
        }
        if (settings.getOutboundTtl() < 0 || settings.getOutboundTtl() > 255) {
            throw new IllegalArgumentException("Outbound TTL must be between 0 and 255 (0 = OS default)");
        }
        OutboundInterfaceSettings.normalize(settings);
        boolean dropLdap = outboundRouteChanged(cached, settings);
        checkSplitPosition(settings.getClientHelloSplitTunnelPosition());
        checkSplitPosition(settings.getClientHelloSplitUpstreamPosition());
        settings.setClientHelloSplitTunnelMode(ClientHelloSplitMode.fromWire(settings.getClientHelloSplitTunnelMode()).name());
        settings.setClientHelloSplitUpstreamMode(ClientHelloSplitMode.fromWire(settings.getClientHelloSplitUpstreamMode()).name());
        settings.setSshAuthMode(SshAuthMode.fromWire(settings.getSshAuthMode()).name());
        repository.saveAll(toEntries(settings));
        // Publish before other afterCommit callbacks. They restart listeners and must not
        // read the previous cache; afterCompletion still drops it so the next get() loads the database.
        AppSettings committed = appSettingsMapper.copy(settings);
        long seen = generation;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                store(seen, committed);
                if (dropLdap) {
                    ldapClient.discardPool();
                }
            }

            @Override
            public void afterCompletion(int status) {
                invalidate();
            }
        });
        return settings;
    }

    @Transactional
    public AppSettings ensureInitialized() {
        if (repository.count() > 0) {
            return fromEntries(repository.findAll());
        }
        AppSettings defaults = defaultsFromProperties();
        repository.saveAll(toEntries(defaults));
        invalidateAfterCompletion();
        return defaults;
    }

    public String networkInterfaceName() {
        return repository.findById(ConfigEntry.NETWORK_INTERFACE)
                .map(entry -> StringUtils.trimToEmpty(entry.getValue()))
                .orElse("");
    }

    @Transactional
    public void saveNetworkInterfaceName(String name) {
        String value = StringUtils.trimToEmpty(name);
        ConfigEntry entry = repository.findById(ConfigEntry.NETWORK_INTERFACE)
                .orElseGet(() -> new ConfigEntry(ConfigEntry.NETWORK_INTERFACE, value));
        entry.setValue(value);
        repository.save(entry);
    }

    @Transactional
    public void addToLong(String key, long delta) {
        ConfigEntry entry = repository.findByIdForUpdate(key).orElseGet(() -> new ConfigEntry(key, "0"));
        long current = ParseUtils.parseLong(entry.getValue(), 0L);
        entry.setValue(Long.toString(current + delta));
        repository.save(entry);
    }

    private AppSettings load() {
        List<ConfigEntry> entries = repository.findAll();
        if (entries.isEmpty()) {
            return defaultsFromProperties();
        }
        return fromEntries(entries);
    }

    private synchronized void store(long loadedGeneration, AppSettings settings) {
        if (generation == loadedGeneration) {
            cached = settings;
        }
    }

    private synchronized void invalidate() {
        generation++;
        cached = null;
    }

    private void invalidateAfterCompletion() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                invalidate();
            }
        });
    }

    private AppSettings defaultsFromProperties() {
        AppSettings settings = new AppSettings();
        settings.setHttpEnabled(properties.getHttp().isEnabled());
        settings.setHttpBindHost(properties.getHttp().getBindHost());
        settings.setHttpPort(properties.getHttp().getPort());
        settings.setHttpsEnabled(properties.getHttps().isEnabled());
        settings.setHttpsBindHost(properties.getHttps().getBindHost());
        settings.setHttpsPort(properties.getHttps().getPort());
        settings.setHttpsServerName(StringUtils.trimToNull(properties.getTls().getServerName()));
        settings.setHttpsCertificatePath(StringUtils.trimToNull(properties.getTls().getCertificatePath()));
        settings.setHttpsPrivateKeyPath(StringUtils.trimToNull(properties.getTls().getPrivateKeyPath()));
        settings.setSocksEnabled(properties.getSocks5().isEnabled());
        settings.setSocksBindHost(properties.getSocks5().getBindHost());
        settings.setSocksPort(properties.getSocks5().getPort());
        settings.setHttpAuthRequired(properties.isHttpAuthRequired());
        settings.setHttpsAuthRequired(properties.isHttpsAuthRequired());
        settings.setSocksAuthRequired(properties.isSocksAuthRequired());
        settings.setSocksUdpEnabled(properties.isSocksUdpEnabled());
        settings.setSshEnabled(properties.getSsh().isEnabled());
        settings.setSshBindHost(properties.getSsh().getBindHost());
        settings.setSshPort(properties.getSsh().getPort());
        settings.setTunnelRelayEnabled(properties.getTunnelRelay().isEnabled());
        settings.setTunnelRelayBindHost(properties.getTunnelRelay().getBindHost());
        settings.setTunnelRelayPort(properties.getTunnelRelay().getPort());
        settings.setTunnelClientEnabled(properties.getTunnelClient().isEnabled());
        settings.setTunnelClientServer(StringUtils.trimToEmpty(properties.getTunnelClient().getServer()));
        settings.setTunnelClientToken(StringUtils.trimToEmpty(properties.getTunnelClient().getToken()));
        settings.setTunnelClientFingerprint(StringUtils.trimToEmpty(properties.getTunnelClient().getFingerprint()));
        settings.setOutboundTtl(properties.getOutboundTtl());
        settings.setClientHelloSplitTunnelEnabled(properties.isClientHelloSplitTunnelEnabled());
        settings.setClientHelloSplitTunnelMode(properties.getClientHelloSplitTunnelMode());
        settings.setClientHelloSplitTunnelPosition(properties.getClientHelloSplitTunnelPosition());
        settings.setClientHelloSplitUpstreamEnabled(properties.isClientHelloSplitUpstreamEnabled());
        settings.setClientHelloSplitUpstreamMode(properties.getClientHelloSplitUpstreamMode());
        settings.setClientHelloSplitUpstreamPosition(properties.getClientHelloSplitUpstreamPosition());
        settings.setHttpHeaderMangleEnabled(properties.isHttpHeaderMangleEnabled());
        settings.setAdminUiLockoutEnabled(properties.getAdminUiLockout().isEnabled());
        settings.setAdminUiLockoutMaxAttempts(properties.getAdminUiLockout().getMaxAttempts());
        settings.setAdminUiLockoutMinutes(properties.getAdminUiLockout().getLockMinutes());
        settings.setRelayUpstreamResolver("1.1.1.1:53");
        return settings;
    }

    private static AppSettings fromEntries(List<ConfigEntry> entries) {
        Map<String, String> map = toMap(entries);
        AppSettings settings = new AppSettings();
        settings.setHttpEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.HTTP_ENABLED), settings.isHttpEnabled()));
        settings.setHttpBindHost(ParseUtils.parseString(map.get(ConfigEntry.HTTP_BIND_HOST), settings.getHttpBindHost()));
        settings.setHttpPort(ParseUtils.parseInt(map.get(ConfigEntry.HTTP_PORT), settings.getHttpPort()));
        settings.setHttpsEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.HTTPS_ENABLED), settings.isHttpsEnabled()));
        settings.setHttpsBindHost(ParseUtils.parseString(map.get(ConfigEntry.HTTPS_BIND_HOST), settings.getHttpsBindHost()));
        settings.setHttpsPort(ParseUtils.parseInt(map.get(ConfigEntry.HTTPS_PORT), settings.getHttpsPort()));
        settings.setHttpsServerName(StringUtils.trimToNull(map.get(ConfigEntry.HTTPS_SERVER_NAME)));
        settings.setHttpsCertificateChain(StringUtils.trimToNull(map.get(ConfigEntry.HTTPS_CERTIFICATE_CHAIN)));
        settings.setHttpsCertificatePath(StringUtils.trimToNull(map.get(ConfigEntry.HTTPS_CERTIFICATE_PATH)));
        settings.setHttpsPrivateKey(StringUtils.trimToNull(map.get(ConfigEntry.HTTPS_PRIVATE_KEY)));
        settings.setHttpsPrivateKeyPath(StringUtils.trimToNull(map.get(ConfigEntry.HTTPS_PRIVATE_KEY_PATH)));
        settings.setAcmeEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.ACME_ENABLED), settings.isAcmeEnabled()));
        settings.setAcmeContactEmail(StringUtils.trimToNull(map.get(ConfigEntry.ACME_CONTACT_EMAIL)));
        settings.setAcmeDirectoryUrl(StringUtils.trimToNull(map.get(ConfigEntry.ACME_DIRECTORY_URL)));
        settings.setAcmeTermsAccepted(ParseUtils.parseBoolean(map.get(ConfigEntry.ACME_TERMS_ACCEPTED), settings.isAcmeTermsAccepted()));
        settings.setAcmeHttpBindHost(ParseUtils.parseString(map.get(ConfigEntry.ACME_HTTP_BIND_HOST), settings.getAcmeHttpBindHost()));
        settings.setAcmeRenewWithinDays(ParseUtils.parseInt(map.get(ConfigEntry.ACME_RENEW_WITHIN_DAYS), settings.getAcmeRenewWithinDays()));
        settings.setAcmeAccountUrl(StringUtils.trimToNull(map.get(ConfigEntry.ACME_ACCOUNT_URL)));
        settings.setSelfSignedEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.SELF_SIGNED_ENABLED), settings.isSelfSignedEnabled()));
        settings.setSelfSignedCountry(StringUtils.trimToNull(map.get(ConfigEntry.SELF_SIGNED_COUNTRY)));
        settings.setSelfSignedState(StringUtils.trimToNull(map.get(ConfigEntry.SELF_SIGNED_STATE)));
        settings.setSelfSignedLocality(StringUtils.trimToNull(map.get(ConfigEntry.SELF_SIGNED_LOCALITY)));
        settings.setSelfSignedOrganization(StringUtils.trimToNull(map.get(ConfigEntry.SELF_SIGNED_ORGANIZATION)));
        settings.setSelfSignedUnit(StringUtils.trimToNull(map.get(ConfigEntry.SELF_SIGNED_UNIT)));
        settings.setSelfSignedEmail(StringUtils.trimToNull(map.get(ConfigEntry.SELF_SIGNED_EMAIL)));
        settings.setSocksEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.SOCKS_ENABLED), settings.isSocksEnabled()));
        settings.setSocksBindHost(ParseUtils.parseString(map.get(ConfigEntry.SOCKS_BIND_HOST), settings.getSocksBindHost()));
        settings.setSocksPort(ParseUtils.parseInt(map.get(ConfigEntry.SOCKS_PORT), settings.getSocksPort()));
        settings.setHttpAuthRequired(ParseUtils.parseBoolean(map.get(ConfigEntry.HTTP_AUTH_REQUIRED), settings.isHttpAuthRequired()));
        settings.setHttpsAuthRequired(ParseUtils.parseBoolean(map.get(ConfigEntry.HTTPS_AUTH_REQUIRED), settings.isHttpsAuthRequired()));
        settings.setSocksAuthRequired(ParseUtils.parseBoolean(map.get(ConfigEntry.SOCKS_AUTH_REQUIRED), settings.isSocksAuthRequired()));
        settings.setSocksUdpEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.SOCKS_UDP_ENABLED), settings.isSocksUdpEnabled()));
        settings.setSshEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.SSH_ENABLED), settings.isSshEnabled()));
        settings.setSshBindHost(ParseUtils.parseString(map.get(ConfigEntry.SSH_BIND_HOST), settings.getSshBindHost()));
        settings.setSshPort(ParseUtils.parseInt(map.get(ConfigEntry.SSH_PORT), settings.getSshPort()));
        settings.setSshAuthMode(SshAuthMode.fromWire(map.get(ConfigEntry.SSH_AUTH_MODE)).name());
        settings.setWebProxyEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.WEB_PROXY_ENABLED), settings.isWebProxyEnabled()));
        settings.setWebProxyHttpTestMode(ParseUtils.parseBoolean(map.get(ConfigEntry.WEB_PROXY_HTTP_TEST_MODE), settings.isWebProxyHttpTestMode()));
        settings.setWebProxyBindHost(map.getOrDefault(ConfigEntry.WEB_PROXY_BIND_HOST, settings.getWebProxyBindHost()));
        settings.setWebProxyPort(ParseUtils.parseInt(map.get(ConfigEntry.WEB_PROXY_PORT), settings.getWebProxyPort()));
        settings.setWebProxyServerName(StringUtils.trimToNull(map.get(ConfigEntry.WEB_PROXY_SERVER_NAME)));
        settings.setWebProxyCustomCertificate(ParseUtils.parseBoolean(map.get(ConfigEntry.WEB_PROXY_CUSTOM_CERTIFICATE), settings.isWebProxyCustomCertificate()));
        settings.setWebProxyCertificateChain(StringUtils.trimToNull(map.get(ConfigEntry.WEB_PROXY_CERTIFICATE_CHAIN)));
        settings.setWebProxyPrivateKey(StringUtils.trimToNull(map.get(ConfigEntry.WEB_PROXY_PRIVATE_KEY)));
        settings.setWebProxyWispTlsEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.WEB_PROXY_WISP_TLS_ENABLED), settings.isWebProxyWispTlsEnabled()));
        settings.setKrbRealm(StringUtils.trimToNull(map.get(ConfigEntry.KRB_REALM)));
        settings.setKrbServicePrincipal(StringUtils.trimToNull(map.get(ConfigEntry.KRB_SERVICE_PRINCIPAL)));
        settings.setKrbKeytabPath(StringUtils.trimToNull(map.get(ConfigEntry.KRB_KEYTAB_PATH)));
        settings.setLdapUrl(StringUtils.trimToNull(map.get(ConfigEntry.LDAP_URL)));
        settings.setLdapBaseDn(StringUtils.trimToNull(map.get(ConfigEntry.LDAP_BASE_DN)));
        settings.setLdapAnonymous(ParseUtils.parseBoolean(map.get(ConfigEntry.LDAP_ANONYMOUS), settings.isLdapAnonymous()));
        settings.setLdapBindDn(StringUtils.trimToNull(map.get(ConfigEntry.LDAP_BIND_DN)));
        settings.setLdapBindPassword(StringUtils.trimToNull(map.get(ConfigEntry.LDAP_BIND_PASSWORD)));
        settings.setLdapStartTls(ParseUtils.parseBoolean(map.get(ConfigEntry.LDAP_START_TLS), settings.isLdapStartTls()));
        settings.setLdapGroupFilter(ParseUtils.parseString(map.get(ConfigEntry.LDAP_GROUP_FILTER), settings.getLdapGroupFilter()));
        settings.setLdapUserGroupsFilter(ParseUtils.parseString(map.get(ConfigEntry.LDAP_USER_GROUPS_FILTER), settings.getLdapUserGroupsFilter()));
        settings.setLdapGroupByNameFilter(ParseUtils.parseString(map.get(ConfigEntry.LDAP_GROUP_BY_NAME_FILTER), settings.getLdapGroupByNameFilter()));
        settings.setLdapUserFilter(ParseUtils.parseString(map.get(ConfigEntry.LDAP_USER_FILTER), settings.getLdapUserFilter()));
        settings.setLdapExternalIdAttribute(ParseUtils.parseString(map.get(ConfigEntry.LDAP_EXTERNAL_ID_ATTRIBUTE), settings.getLdapExternalIdAttribute()));
        settings.setLdapExternalIdBinary(ParseUtils.parseBoolean(map.get(ConfigEntry.LDAP_EXTERNAL_ID_BINARY), settings.isLdapExternalIdBinary()));
        settings.setLdapUsernameAttribute(ParseUtils.parseString(map.get(ConfigEntry.LDAP_USERNAME_ATTRIBUTE), settings.getLdapUsernameAttribute()));
        settings.setLdapStripRealm(ParseUtils.parseBoolean(map.get(ConfigEntry.LDAP_STRIP_REALM), settings.isLdapStripRealm()));
        settings.setRelayDnsEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.RELAY_DNS_ENABLED), settings.isRelayDnsEnabled()));
        settings.setRelayDnsBindHost(ParseUtils.parseString(map.get(ConfigEntry.RELAY_DNS_BIND_HOST), settings.getRelayDnsBindHost()));
        settings.setRelayDnsPort(ParseUtils.parseInt(map.get(ConfigEntry.RELAY_DNS_PORT), settings.getRelayDnsPort()));
        settings.setRelayTcpEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.RELAY_TCP_ENABLED), settings.isRelayTcpEnabled()));
        settings.setRelayTcpBindHost(ParseUtils.parseString(map.get(ConfigEntry.RELAY_TCP_BIND_HOST), settings.getRelayTcpBindHost()));
        settings.setRelayTcpPort(ParseUtils.parseInt(map.get(ConfigEntry.RELAY_TCP_PORT), settings.getRelayTcpPort()));
        settings.setRelayTcpUseUpstream(ParseUtils.parseBoolean(map.get(ConfigEntry.RELAY_TCP_USE_UPSTREAM), settings.isRelayTcpUseUpstream()));
        settings.setRelayDohEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.RELAY_DOH_ENABLED), settings.isRelayDohEnabled()));
        settings.setRelayDohBindHost(ParseUtils.parseString(map.get(ConfigEntry.RELAY_DOH_BIND_HOST), settings.getRelayDohBindHost()));
        settings.setRelayDohPort(ParseUtils.parseInt(map.get(ConfigEntry.RELAY_DOH_PORT), settings.getRelayDohPort()));
        settings.setRelayDoqEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.RELAY_DOQ_ENABLED), settings.isRelayDoqEnabled()));
        settings.setRelayDoqBindHost(ParseUtils.parseString(map.get(ConfigEntry.RELAY_DOQ_BIND_HOST), settings.getRelayDoqBindHost()));
        settings.setRelayDoqPort(ParseUtils.parseInt(map.get(ConfigEntry.RELAY_DOQ_PORT), settings.getRelayDoqPort()));
        settings.setRelayDotEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.RELAY_DOT_ENABLED), settings.isRelayDotEnabled()));
        settings.setRelayDotBindHost(ParseUtils.parseString(map.get(ConfigEntry.RELAY_DOT_BIND_HOST), settings.getRelayDotBindHost()));
        settings.setRelayDotPort(ParseUtils.parseInt(map.get(ConfigEntry.RELAY_DOT_PORT), settings.getRelayDotPort()));
        settings.setRelayDoh3Enabled(ParseUtils.parseBoolean(map.get(ConfigEntry.RELAY_DOH3_ENABLED), settings.isRelayDoh3Enabled()));
        settings.setRelayDoh3BindHost(ParseUtils.parseString(map.get(ConfigEntry.RELAY_DOH3_BIND_HOST), settings.getRelayDoh3BindHost()));
        settings.setRelayDoh3Port(ParseUtils.parseInt(map.get(ConfigEntry.RELAY_DOH3_PORT), settings.getRelayDoh3Port()));
        settings.setRelayAdvertisedAddress(StringUtils.trimToNull(map.get(ConfigEntry.RELAY_ADVERTISED_ADDRESS)));
        settings.setRelayUpstreamResolver(ParseUtils.parseString(map.get(ConfigEntry.RELAY_UPSTREAM_RESOLVER), settings.getRelayUpstreamResolver()));
        settings.setSiteEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.SITE_ENABLED), settings.isSiteEnabled()));
        settings.setSiteBindHost(ParseUtils.parseString(map.get(ConfigEntry.SITE_BIND_HOST), settings.getSiteBindHost()));
        settings.setSitePort(ParseUtils.parseInt(map.get(ConfigEntry.SITE_PORT), settings.getSitePort()));
        settings.setOutboundTtl(ParseUtils.parseInt(map.get(ConfigEntry.OUTBOUND_TTL), settings.getOutboundTtl()));
        settings.setOutboundInterface(StringUtils.trimToEmpty(map.get(ConfigEntry.OUTBOUND_INTERFACE)));
        settings.setOutboundInterfaceDns(ParseUtils.parseBoolean(map.get(ConfigEntry.OUTBOUND_INTERFACE_DNS),
                settings.isOutboundInterfaceDns()));
        settings.setOutboundInterfaceDnsServer(ParseUtils.parseString(map.get(ConfigEntry.OUTBOUND_INTERFACE_DNS_SERVER),
                settings.getOutboundInterfaceDnsServer()));
        settings.setClientHelloSplitTunnelEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.CLIENT_HELLO_SPLIT_TUNNEL_ENABLED), settings.isClientHelloSplitTunnelEnabled()));
        settings.setClientHelloSplitTunnelMode(ParseUtils.parseString(map.get(ConfigEntry.CLIENT_HELLO_SPLIT_TUNNEL_MODE), settings.getClientHelloSplitTunnelMode()));
        settings.setClientHelloSplitTunnelPosition(ParseUtils.parseInt(map.get(ConfigEntry.CLIENT_HELLO_SPLIT_TUNNEL_POSITION), settings.getClientHelloSplitTunnelPosition()));
        settings.setClientHelloSplitUpstreamEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.CLIENT_HELLO_SPLIT_UPSTREAM_ENABLED), settings.isClientHelloSplitUpstreamEnabled()));
        settings.setClientHelloSplitUpstreamMode(ParseUtils.parseString(map.get(ConfigEntry.CLIENT_HELLO_SPLIT_UPSTREAM_MODE), settings.getClientHelloSplitUpstreamMode()));
        settings.setClientHelloSplitUpstreamPosition(ParseUtils.parseInt(map.get(ConfigEntry.CLIENT_HELLO_SPLIT_UPSTREAM_POSITION), settings.getClientHelloSplitUpstreamPosition()));
        settings.setHttpHeaderMangleEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.HTTP_HEADER_MANGLE_ENABLED), settings.isHttpHeaderMangleEnabled()));
        settings.setAdminUiLockoutEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.ADMIN_UI_LOCKOUT_ENABLED), settings.isAdminUiLockoutEnabled()));
        settings.setAdminUiLockoutMaxAttempts(ParseUtils.parseInt(map.get(ConfigEntry.ADMIN_UI_LOCKOUT_MAX_ATTEMPTS), settings.getAdminUiLockoutMaxAttempts()));
        settings.setAdminUiLockoutMinutes(ParseUtils.parseInt(map.get(ConfigEntry.ADMIN_UI_LOCKOUT_MINUTES), settings.getAdminUiLockoutMinutes()));
        settings.setBytesUpTotal(ParseUtils.parseLong(map.get(ConfigEntry.BYTES_UP_TOTAL), 0L));
        settings.setBytesDownTotal(ParseUtils.parseLong(map.get(ConfigEntry.BYTES_DOWN_TOTAL), 0L));
        settings.setDecoyEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.DECOY_ENABLED), settings.isDecoyEnabled()));
        settings.setDecoyTitle(StringUtils.trimToNull(map.get(ConfigEntry.DECOY_TITLE)));
        settings.setTunnelRelayEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.TUNNEL_RELAY_ENABLED), settings.isTunnelRelayEnabled()));
        settings.setTunnelRelayBindHost(ParseUtils.parseString(map.get(ConfigEntry.TUNNEL_RELAY_BIND_HOST), settings.getTunnelRelayBindHost()));
        settings.setTunnelRelayPort(ParseUtils.parseInt(map.get(ConfigEntry.TUNNEL_RELAY_PORT), settings.getTunnelRelayPort()));
        settings.setTunnelClientEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.TUNNEL_CLIENT_ENABLED), settings.isTunnelClientEnabled()));
        settings.setTunnelClientServer(StringUtils.trimToEmpty(map.get(ConfigEntry.TUNNEL_CLIENT_SERVER)));
        settings.setTunnelClientToken(StringUtils.trimToEmpty(map.get(ConfigEntry.TUNNEL_CLIENT_TOKEN)));
        settings.setTunnelClientFingerprint(StringUtils.trimToEmpty(map.get(ConfigEntry.TUNNEL_CLIENT_FINGERPRINT)));
        settings.setTunnelStationUuid(StringUtils.trimToEmpty(map.get(ConfigEntry.TUNNEL_STATION_UUID)));
        settings.setTunnelStationPassword(StringUtils.trimToEmpty(map.get(ConfigEntry.TUNNEL_STATION_PASSWORD)));
        settings.setTunnelClipboardEnabled(ParseUtils.parseBoolean(map.get(ConfigEntry.TUNNEL_CLIPBOARD_ENABLED),
                settings.isTunnelClipboardEnabled()));
        return settings;
    }

    private static List<ConfigEntry> toEntries(AppSettings settings) {
        List<ConfigEntry> entries = new ArrayList<>();
        entries.add(new ConfigEntry(ConfigEntry.HTTP_ENABLED, Boolean.toString(settings.isHttpEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.HTTP_BIND_HOST, settings.getHttpBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.HTTP_PORT, Integer.toString(settings.getHttpPort())));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_ENABLED, Boolean.toString(settings.isHttpsEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_BIND_HOST, settings.getHttpsBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_PORT, Integer.toString(settings.getHttpsPort())));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_SERVER_NAME, settings.getHttpsServerName()));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_CERTIFICATE_CHAIN, settings.getHttpsCertificateChain()));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_CERTIFICATE_PATH, settings.getHttpsCertificatePath()));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_PRIVATE_KEY, settings.getHttpsPrivateKey()));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_PRIVATE_KEY_PATH, settings.getHttpsPrivateKeyPath()));
        entries.add(new ConfigEntry(ConfigEntry.ACME_ENABLED, Boolean.toString(settings.isAcmeEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.ACME_CONTACT_EMAIL, settings.getAcmeContactEmail()));
        entries.add(new ConfigEntry(ConfigEntry.ACME_DIRECTORY_URL, settings.getAcmeDirectoryUrl()));
        entries.add(new ConfigEntry(ConfigEntry.ACME_TERMS_ACCEPTED, Boolean.toString(settings.isAcmeTermsAccepted())));
        entries.add(new ConfigEntry(ConfigEntry.ACME_HTTP_BIND_HOST, settings.getAcmeHttpBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.ACME_RENEW_WITHIN_DAYS, Integer.toString(settings.getAcmeRenewWithinDays())));
        entries.add(new ConfigEntry(ConfigEntry.ACME_ACCOUNT_URL, settings.getAcmeAccountUrl()));
        entries.add(new ConfigEntry(ConfigEntry.SELF_SIGNED_ENABLED, Boolean.toString(settings.isSelfSignedEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.SELF_SIGNED_COUNTRY, settings.getSelfSignedCountry()));
        entries.add(new ConfigEntry(ConfigEntry.SELF_SIGNED_STATE, settings.getSelfSignedState()));
        entries.add(new ConfigEntry(ConfigEntry.SELF_SIGNED_LOCALITY, settings.getSelfSignedLocality()));
        entries.add(new ConfigEntry(ConfigEntry.SELF_SIGNED_ORGANIZATION, settings.getSelfSignedOrganization()));
        entries.add(new ConfigEntry(ConfigEntry.SELF_SIGNED_UNIT, settings.getSelfSignedUnit()));
        entries.add(new ConfigEntry(ConfigEntry.SELF_SIGNED_EMAIL, settings.getSelfSignedEmail()));
        entries.add(new ConfigEntry(ConfigEntry.SOCKS_ENABLED, Boolean.toString(settings.isSocksEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.SOCKS_BIND_HOST, settings.getSocksBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.SOCKS_PORT, Integer.toString(settings.getSocksPort())));
        entries.add(new ConfigEntry(ConfigEntry.HTTP_AUTH_REQUIRED, Boolean.toString(settings.isHttpAuthRequired())));
        entries.add(new ConfigEntry(ConfigEntry.HTTPS_AUTH_REQUIRED, Boolean.toString(settings.isHttpsAuthRequired())));
        entries.add(new ConfigEntry(ConfigEntry.SOCKS_AUTH_REQUIRED, Boolean.toString(settings.isSocksAuthRequired())));
        entries.add(new ConfigEntry(ConfigEntry.SOCKS_UDP_ENABLED, Boolean.toString(settings.isSocksUdpEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.SSH_ENABLED, Boolean.toString(settings.isSshEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.SSH_BIND_HOST, settings.getSshBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.SSH_PORT, Integer.toString(settings.getSshPort())));
        entries.add(new ConfigEntry(ConfigEntry.SSH_AUTH_MODE, settings.getSshAuthMode()));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_ENABLED, String.valueOf(settings.isWebProxyEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_HTTP_TEST_MODE, String.valueOf(settings.isWebProxyHttpTestMode())));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_BIND_HOST, settings.getWebProxyBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_PORT, String.valueOf(settings.getWebProxyPort())));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_SERVER_NAME, settings.getWebProxyServerName()));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_CUSTOM_CERTIFICATE, String.valueOf(settings.isWebProxyCustomCertificate())));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_CERTIFICATE_CHAIN, settings.getWebProxyCertificateChain()));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_PRIVATE_KEY, settings.getWebProxyPrivateKey()));
        entries.add(new ConfigEntry(ConfigEntry.WEB_PROXY_WISP_TLS_ENABLED, String.valueOf(settings.isWebProxyWispTlsEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.KRB_REALM, settings.getKrbRealm()));
        entries.add(new ConfigEntry(ConfigEntry.KRB_SERVICE_PRINCIPAL, settings.getKrbServicePrincipal()));
        entries.add(new ConfigEntry(ConfigEntry.KRB_KEYTAB_PATH, settings.getKrbKeytabPath()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_URL, settings.getLdapUrl()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_BASE_DN, settings.getLdapBaseDn()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_ANONYMOUS, Boolean.toString(settings.isLdapAnonymous())));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_BIND_DN, settings.getLdapBindDn()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_BIND_PASSWORD, settings.getLdapBindPassword()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_START_TLS, Boolean.toString(settings.isLdapStartTls())));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_GROUP_FILTER, settings.getLdapGroupFilter()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_USER_GROUPS_FILTER, settings.getLdapUserGroupsFilter()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_GROUP_BY_NAME_FILTER, settings.getLdapGroupByNameFilter()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_USER_FILTER, settings.getLdapUserFilter()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_EXTERNAL_ID_ATTRIBUTE, settings.getLdapExternalIdAttribute()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_EXTERNAL_ID_BINARY, Boolean.toString(settings.isLdapExternalIdBinary())));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_USERNAME_ATTRIBUTE, settings.getLdapUsernameAttribute()));
        entries.add(new ConfigEntry(ConfigEntry.LDAP_STRIP_REALM, Boolean.toString(settings.isLdapStripRealm())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DNS_ENABLED, Boolean.toString(settings.isRelayDnsEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DNS_BIND_HOST, settings.getRelayDnsBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DNS_PORT, Integer.toString(settings.getRelayDnsPort())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_TCP_ENABLED, Boolean.toString(settings.isRelayTcpEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_TCP_BIND_HOST, settings.getRelayTcpBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_TCP_PORT, Integer.toString(settings.getRelayTcpPort())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_TCP_USE_UPSTREAM, Boolean.toString(settings.isRelayTcpUseUpstream())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOH_ENABLED, Boolean.toString(settings.isRelayDohEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOH_BIND_HOST, settings.getRelayDohBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOH_PORT, Integer.toString(settings.getRelayDohPort())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOQ_ENABLED, Boolean.toString(settings.isRelayDoqEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOQ_BIND_HOST, settings.getRelayDoqBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOQ_PORT, Integer.toString(settings.getRelayDoqPort())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOT_ENABLED, Boolean.toString(settings.isRelayDotEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOT_BIND_HOST, settings.getRelayDotBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOT_PORT, Integer.toString(settings.getRelayDotPort())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOH3_ENABLED, Boolean.toString(settings.isRelayDoh3Enabled())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOH3_BIND_HOST, settings.getRelayDoh3BindHost()));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_DOH3_PORT, Integer.toString(settings.getRelayDoh3Port())));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_ADVERTISED_ADDRESS, settings.getRelayAdvertisedAddress()));
        entries.add(new ConfigEntry(ConfigEntry.RELAY_UPSTREAM_RESOLVER, settings.getRelayUpstreamResolver()));
        entries.add(new ConfigEntry(ConfigEntry.SITE_ENABLED, Boolean.toString(settings.isSiteEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.SITE_BIND_HOST, settings.getSiteBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.SITE_PORT, Integer.toString(settings.getSitePort())));
        entries.add(new ConfigEntry(ConfigEntry.OUTBOUND_TTL, Integer.toString(settings.getOutboundTtl())));
        entries.add(new ConfigEntry(ConfigEntry.OUTBOUND_INTERFACE, StringUtils.trimToEmpty(settings.getOutboundInterface())));
        entries.add(new ConfigEntry(ConfigEntry.OUTBOUND_INTERFACE_DNS, Boolean.toString(settings.isOutboundInterfaceDns())));
        entries.add(new ConfigEntry(ConfigEntry.OUTBOUND_INTERFACE_DNS_SERVER,
                StringUtils.trimToEmpty(settings.getOutboundInterfaceDnsServer())));
        entries.add(new ConfigEntry(ConfigEntry.CLIENT_HELLO_SPLIT_TUNNEL_ENABLED, Boolean.toString(settings.isClientHelloSplitTunnelEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.CLIENT_HELLO_SPLIT_TUNNEL_MODE, settings.getClientHelloSplitTunnelMode()));
        entries.add(new ConfigEntry(ConfigEntry.CLIENT_HELLO_SPLIT_TUNNEL_POSITION, Integer.toString(settings.getClientHelloSplitTunnelPosition())));
        entries.add(new ConfigEntry(ConfigEntry.CLIENT_HELLO_SPLIT_UPSTREAM_ENABLED, Boolean.toString(settings.isClientHelloSplitUpstreamEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.CLIENT_HELLO_SPLIT_UPSTREAM_MODE, settings.getClientHelloSplitUpstreamMode()));
        entries.add(new ConfigEntry(ConfigEntry.CLIENT_HELLO_SPLIT_UPSTREAM_POSITION, Integer.toString(settings.getClientHelloSplitUpstreamPosition())));
        entries.add(new ConfigEntry(ConfigEntry.HTTP_HEADER_MANGLE_ENABLED, Boolean.toString(settings.isHttpHeaderMangleEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.ADMIN_UI_LOCKOUT_ENABLED, Boolean.toString(settings.isAdminUiLockoutEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.ADMIN_UI_LOCKOUT_MAX_ATTEMPTS, Integer.toString(settings.getAdminUiLockoutMaxAttempts())));
        entries.add(new ConfigEntry(ConfigEntry.ADMIN_UI_LOCKOUT_MINUTES, Integer.toString(settings.getAdminUiLockoutMinutes())));
        entries.add(new ConfigEntry(ConfigEntry.BYTES_UP_TOTAL, Long.toString(settings.getBytesUpTotal())));
        entries.add(new ConfigEntry(ConfigEntry.BYTES_DOWN_TOTAL, Long.toString(settings.getBytesDownTotal())));
        entries.add(new ConfigEntry(ConfigEntry.DECOY_ENABLED, Boolean.toString(settings.isDecoyEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.DECOY_TITLE, settings.getDecoyTitle()));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_RELAY_ENABLED, Boolean.toString(settings.isTunnelRelayEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_RELAY_BIND_HOST, settings.getTunnelRelayBindHost()));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_RELAY_PORT, Integer.toString(settings.getTunnelRelayPort())));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_CLIENT_ENABLED, Boolean.toString(settings.isTunnelClientEnabled())));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_CLIENT_SERVER, settings.getTunnelClientServer()));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_CLIENT_TOKEN, settings.getTunnelClientToken()));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_CLIENT_FINGERPRINT, settings.getTunnelClientFingerprint()));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_STATION_UUID, settings.getTunnelStationUuid()));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_STATION_PASSWORD, settings.getTunnelStationPassword()));
        entries.add(new ConfigEntry(ConfigEntry.TUNNEL_CLIPBOARD_ENABLED, Boolean.toString(settings.isTunnelClipboardEnabled())));
        return entries;
    }

    private static boolean outboundRouteChanged(AppSettings before, AppSettings after) {
        if (before == null) {
            return !StringUtils.trimToEmpty(after.getOutboundInterface()).isEmpty() || after.isOutboundInterfaceDns();
        }
        return !Objects.equals(StringUtils.trimToEmpty(before.getOutboundInterface()),
                StringUtils.trimToEmpty(after.getOutboundInterface()))
                || before.isOutboundInterfaceDns() != after.isOutboundInterfaceDns()
                || !Objects.equals(StringUtils.trimToEmpty(before.getOutboundInterfaceDnsServer()),
                StringUtils.trimToEmpty(after.getOutboundInterfaceDnsServer()));
    }

    private static void checkSplitPosition(int position) {
        if (position < TlsRecordSplitter.MIN_POSITION || position > TlsRecordSplitter.MAX_POSITION) {
            throw new IllegalArgumentException("ClientHello split position must be between "
                    + TlsRecordSplitter.MIN_POSITION + " and " + TlsRecordSplitter.MAX_POSITION);
        }
    }

    private static Map<String, String> toMap(List<ConfigEntry> entries) {
        Map<String, String> map = new HashMap<>();
        for (ConfigEntry entry : entries) {
            map.put(entry.getKey(), entry.getValue());
        }
        return map;
    }
}
