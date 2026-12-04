package io.github.connellite.proxy.proxy.ssh;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.sshd.common.AttributeRepository;
import org.apache.sshd.server.auth.gss.GSSAuthenticator;
import org.apache.sshd.server.session.ServerSession;
import org.ietf.jgss.GSSCredential;
import org.ietf.jgss.GSSException;
import org.ietf.jgss.GSSManager;

import javax.security.auth.login.LoginException;
import java.net.UnknownHostException;

/**
 * Kerberos {@code gssapi-with-mic} for the SSH listener, like OpenSSH's {@code GSSAPIAuthentication}.
 * SSHD accepts the security context with the keytab and checks the MIC; this class then hands the
 * SSH user name and the client principal to {@link Login}, which decides access.
 */
@Slf4j
public class ProxyGssAuthenticator extends GSSAuthenticator {

    /** User name from the first {@code SSH_MSG_USERAUTH_REQUEST}; the principal arrives later. */
    static final AttributeRepository.AttributeKey<String> SSH_USER = new AttributeRepository.AttributeKey<>();

    @FunctionalInterface
    public interface Login {
        boolean login(ServerSession session, String sshUsername, String principal);
    }

    private final String servicePrincipal;
    private final String keytabPath;
    private final Login login;

    public ProxyGssAuthenticator(String servicePrincipal, String keytabPath, Login login) {
        this.servicePrincipal = servicePrincipal;
        this.keytabPath = keytabPath;
        this.login = login;
        setServicePrincipalName(servicePrincipal);
        setKeytabFile(keytabPath);
    }

    @Override
    public boolean validateInitialUser(ServerSession session, String user) {
        if (StringUtils.isBlank(user)) {
            return false;
        }
        session.setAttribute(SSH_USER, user);
        return true;
    }

    @Override
    public boolean validateIdentity(ServerSession session, String identity) {
        String user = session.getAttribute(SSH_USER);
        if (user == null || StringUtils.isBlank(identity)) {
            return false;
        }
        return login.login(session, user, identity);
    }

    /** A missing or wrong keytab fails this method only; password and key logins keep working in MIX mode. */
    @Override
    public GSSCredential getGSSCredential(GSSManager mgr) throws UnknownHostException {
        try {
            return super.getGSSCredential(mgr);
        } catch (LoginException | GSSException ex) {
            log.warn("Kerberos acceptor credential for {} from keytab {} is unavailable: {}",
                    servicePrincipal, keytabPath, ex.toString());
            return null;
        }
    }
}
