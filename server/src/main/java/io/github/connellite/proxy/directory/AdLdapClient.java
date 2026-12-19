package io.github.connellite.proxy.directory;

import com.unboundid.asn1.ASN1OctetString;
import com.unboundid.ldap.sdk.BindRequest;
import com.unboundid.ldap.sdk.ExtendedResult;
import com.unboundid.ldap.sdk.FailoverServerSet;
import com.unboundid.ldap.sdk.Filter;
import com.unboundid.ldap.sdk.LDAPConnection;
import com.unboundid.ldap.sdk.LDAPConnectionOptions;
import com.unboundid.ldap.sdk.LDAPConnectionPool;
import com.unboundid.ldap.sdk.LDAPException;
import com.unboundid.ldap.sdk.LDAPURL;
import com.unboundid.ldap.sdk.PostConnectProcessor;
import com.unboundid.ldap.sdk.ResultCode;
import com.unboundid.ldap.sdk.SearchRequest;
import com.unboundid.ldap.sdk.SearchResult;
import com.unboundid.ldap.sdk.SearchResultEntry;
import com.unboundid.ldap.sdk.SearchScope;
import com.unboundid.ldap.sdk.ServerSet;
import com.unboundid.ldap.sdk.SimpleBindRequest;
import com.unboundid.ldap.sdk.SingleServerSet;
import com.unboundid.ldap.sdk.StartTLSPostConnectProcessor;
import com.unboundid.ldap.sdk.controls.SimplePagedResultsControl;
import com.unboundid.ldap.sdk.extensions.StartTLSExtendedRequest;
import com.unboundid.util.ssl.HostNameSSLSocketVerifier;
import com.unboundid.util.ssl.JVMDefaultTrustManager;
import com.unboundid.util.ssl.SSLUtil;
import io.github.connellite.proxy.proxy.outbound.socket.OutboundSocketFactory;
import io.github.connellite.proxy.proxy.outbound.socket.OutboundSslSocketFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Component;

import javax.net.SocketFactory;
import javax.net.ssl.SSLContext;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * Thin UnboundID wrapper: connection pool, StartTLS/LDAPS, simple bind and paged subtree searches.
 * Certificates are checked against the JVM trust store with host name verification.
 */
@Slf4j
@Component
public class AdLdapClient implements DisposableBean {

    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int RESPONSE_TIMEOUT_MS = 15_000;
    private static final int MAX_POOL_SIZE = 4;
    private static final long MAX_CONNECTION_AGE_MS = 30 * 60 * 1000L;
    private static final int PAGE_SIZE = 500;
    /** Upper bound on entries collected by one search, across pages. */
    private static final int MAX_ENTRIES = 20_000;

    private LDAPConnectionPool pool;
    private LdapConnectionSettings poolSettings;

    /**
     * Subtree search under {@code baseDn}. Pages through results so AD's MaxPageSize does not cut the list.
     */
    public List<SearchResultEntry> search(LdapConnectionSettings settings, String baseDn, Filter filter,
                                          String... attributes) throws LDAPException {
        LDAPConnectionPool current = pool(settings);
        LDAPConnection connection = current.getConnection();
        try {
            List<SearchResultEntry> entries = pagedSearch(connection, baseDn, filter, attributes);
            current.releaseConnection(connection);
            return entries;
        } catch (LDAPException ex) {
            current.releaseConnectionAfterException(connection, ex);
            throw ex;
        }
    }

    /**
     * Opens a fresh connection with these settings (not the pool), binds and reads {@code baseDn}.
     */
    public void verify(LdapConnectionSettings settings, String baseDn) throws LDAPException {
        requireConfigured(settings);
        SSLContext sslContext = sslContext();
        try (LDAPConnection connection = serverSet(settings, sslContext).getConnection()) {
            startTls(connection, settings, sslContext);
            BindRequest bind = bindRequest(settings);
            if (bind != null) {
                connection.bind(bind);
            }
            if (connection.getEntry(baseDn, "1.1") == null) {
                throw new LDAPException(ResultCode.NO_SUCH_OBJECT, "Base DN not found: " + baseDn);
            }
        }
    }

    /**
     * Simple bind as {@code userDn} on a fresh connection (never the service-account pool).
     * An empty password is refused here: AD treats it as an unauthenticated bind and reports success.
     *
     * @return false when AD rejects the password
     */
    public boolean checkPassword(LdapConnectionSettings settings, String userDn, String password) throws LDAPException {
        if (password == null || password.isEmpty()) {
            return false;
        }
        if (settings.urls().isEmpty()) {
            throw new LDAPException(ResultCode.PARAM_ERROR, "LDAP URL is not set");
        }
        SSLContext sslContext = sslContext();
        try (LDAPConnection connection = serverSet(settings, sslContext).getConnection()) {
            startTls(connection, settings, sslContext);
            connection.bind(new SimpleBindRequest(userDn, password));
            return true;
        } catch (LDAPException ex) {
            if (ex.getResultCode() == ResultCode.INVALID_CREDENTIALS) {
                return false;
            }
            throw ex;
        }
    }

    @Override
    public synchronized void destroy() {
        closePool();
    }

    private synchronized LDAPConnectionPool pool(LdapConnectionSettings settings) throws LDAPException {
        if (pool != null && !pool.isClosed() && settings.equals(poolSettings)) {
            return pool;
        }
        closePool();
        requireConfigured(settings);
        SSLContext sslContext = sslContext();
        PostConnectProcessor startTls = settings.startTls() ? new StartTLSPostConnectProcessor(sslContext) : null;
        LDAPConnectionPool created = new LDAPConnectionPool(serverSet(settings, sslContext), bindRequest(settings),
                1, MAX_POOL_SIZE, startTls);
        created.setConnectionPoolName("proxy-ad");
        created.setRetryFailedOperationsDueToInvalidConnections(true);
        created.setMaxConnectionAgeMillis(MAX_CONNECTION_AGE_MS);
        pool = created;
        poolSettings = settings;
        log.info("LDAP connection pool opened for {}", settings.urls());
        return created;
    }

    /** Drops pooled sockets so the next lookup opens them on the current outbound interface. */
    public synchronized void discardPool() {
        closePool();
    }

    private void closePool() {
        if (pool != null) {
            pool.close();
            pool = null;
            poolSettings = null;
        }
    }

    private static List<SearchResultEntry> pagedSearch(LDAPConnection connection, String baseDn, Filter filter,
                                                       String... attributes) throws LDAPException {
        List<SearchResultEntry> entries = new ArrayList<>();
        SearchRequest request = new SearchRequest(baseDn, SearchScope.SUB, filter, attributes);
        request.setResponseTimeoutMillis(RESPONSE_TIMEOUT_MS);
        ASN1OctetString cookie = null;
        do {
            request.setControls(new SimplePagedResultsControl(PAGE_SIZE, cookie));
            SearchResult result = connection.search(request);
            entries.addAll(result.getSearchEntries());
            if (entries.size() >= MAX_ENTRIES) {
                log.warn("LDAP search under {} stopped at {} entries", baseDn, entries.size());
                break;
            }
            SimplePagedResultsControl response = SimplePagedResultsControl.get(result);
            cookie = response == null ? null : response.getCookie();
        } while (cookie != null && cookie.getValueLength() > 0);
        return entries;
    }

    private static ServerSet serverSet(LdapConnectionSettings settings, SSLContext sslContext) throws LDAPException {
        LDAPConnectionOptions options = new LDAPConnectionOptions();
        options.setConnectTimeoutMillis(CONNECT_TIMEOUT_MS);
        options.setResponseTimeoutMillis(RESPONSE_TIMEOUT_MS);
        options.setSSLSocketVerifier(new HostNameSSLSocketVerifier(true));
        List<ServerSet> servers = new ArrayList<>();
        for (String url : settings.urls()) {
            LDAPURL parsed = new LDAPURL(url);
            boolean ldaps = "ldaps".equalsIgnoreCase(parsed.getScheme());
            if (ldaps && settings.startTls()) {
                throw new LDAPException(ResultCode.PARAM_ERROR, "StartTLS cannot be combined with ldaps://");
            }
            SocketFactory socketFactory = ldaps
                    ? new OutboundSslSocketFactory(sslContext.getSocketFactory())
                    : new OutboundSocketFactory();
            servers.add(new SingleServerSet(parsed.getHost(), parsed.getPort(), socketFactory, options));
        }
        return servers.size() == 1 ? servers.get(0) : new FailoverServerSet(servers.toArray(new ServerSet[0]));
    }

    private static void startTls(LDAPConnection connection, LdapConnectionSettings settings, SSLContext sslContext)
            throws LDAPException {
        if (!settings.startTls()) {
            return;
        }
        ExtendedResult result = connection.processExtendedOperation(new StartTLSExtendedRequest(sslContext));
        if (result.getResultCode() != ResultCode.SUCCESS) {
            throw new LDAPException(result);
        }
    }

    private static BindRequest bindRequest(LdapConnectionSettings settings) {
        return settings.anonymous() ? null : new SimpleBindRequest(settings.bindDn(), settings.password());
    }

    private static SSLContext sslContext() throws LDAPException {
        try {
            return new SSLUtil(JVMDefaultTrustManager.getInstance()).createSSLContext();
        } catch (GeneralSecurityException ex) {
            throw new LDAPException(ResultCode.LOCAL_ERROR, "Cannot create TLS context: " + ex.getMessage(), ex);
        }
    }

    private static void requireConfigured(LdapConnectionSettings settings) throws LDAPException {
        if (settings.urls().isEmpty()) {
            throw new LDAPException(ResultCode.PARAM_ERROR, "LDAP URL is not set");
        }
        if (!settings.anonymous() && !settings.isConfigured()) {
            throw new LDAPException(ResultCode.PARAM_ERROR, "LDAP bind DN and password are required unless anonymous");
        }
    }
}
