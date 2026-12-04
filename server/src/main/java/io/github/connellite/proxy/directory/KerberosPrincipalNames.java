package io.github.connellite.proxy.directory;

import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;

/**
 * Splits Kerberos principal names such as {@code alice@CORP.EXAMPLE} or {@code host/proxy.corp.example@CORP.EXAMPLE}.
 */
@UtilityClass
public final class KerberosPrincipalNames {

    /** Text after the last {@code @}, or null when the principal has no realm. */
    public static String realm(String principal) {
        if (principal == null) {
            return null;
        }
        int at = principal.lastIndexOf('@');
        return at < 0 || at == principal.length() - 1 ? null : principal.substring(at + 1);
    }

    /** Text before the last {@code @}, including any {@code /instance}. */
    public static String withoutRealm(String principal) {
        if (principal == null) {
            return null;
        }
        int at = principal.lastIndexOf('@');
        return at < 0 ? principal : principal.substring(0, at);
    }

    /** A blank expected realm accepts any realm. */
    public static boolean inRealm(String principal, String expectedRealm) {
        if (StringUtils.isBlank(expectedRealm)) {
            return true;
        }
        String realm = realm(principal);
        return realm != null && realm.equalsIgnoreCase(expectedRealm.trim());
    }

    /**
     * Value substituted for {@code {0}} in the LDAP user filter. Principals with an instance
     * ({@code alice/admin@REALM}) are not user logins and yield null.
     */
    public static String ldapLogin(String principal, boolean stripRealm) {
        String name = withoutRealm(principal);
        if (StringUtils.isBlank(name) || name.indexOf('/') >= 0) {
            return null;
        }
        return stripRealm ? name : principal;
    }

    /**
     * Value substituted for {@code {0}} in the LDAP user filter for a name typed on a login form.
     * {@code DOMAIN\alice} becomes {@code alice}; {@code alice@realm} is handled like a principal.
     */
    public static String formLogin(String username, boolean stripRealm) {
        String name = StringUtils.trimToNull(username);
        if (name == null) {
            return null;
        }
        int slash = name.lastIndexOf('\\');
        if (slash >= 0) {
            name = StringUtils.trimToNull(name.substring(slash + 1));
            if (name == null || name.indexOf('@') >= 0) {
                return null;
            }
        }
        return ldapLogin(name, stripRealm);
    }

    /** Appends {@code @REALM} to a service principal that has none, so no default realm is needed. */
    public static String servicePrincipal(String spn, String realm) {
        String name = StringUtils.trimToNull(spn);
        if (name == null || name.indexOf('@') >= 0 || StringUtils.isBlank(realm)) {
            return name;
        }
        return name + "@" + realm.trim().toUpperCase(Locale.ROOT);
    }
}
