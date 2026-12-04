package io.github.connellite.proxy.directory;

import io.github.connellite.proxy.dto.AppSettings;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * What it takes to open and bind an LDAP connection. A pool is reused while this stays equal.
 *
 * @param urls      one or more {@code ldap://} / {@code ldaps://} URLs, tried in order
 * @param anonymous skip the simple bind
 * @param bindDn    service account DN or {@code user@domain}
 * @param password  service account password
 * @param startTls  upgrade {@code ldap://} with StartTLS before binding
 */
public record LdapConnectionSettings(List<String> urls, boolean anonymous, String bindDn, String password,
                                     boolean startTls) {

    public static LdapConnectionSettings from(AppSettings settings) {
        List<String> urls = new ArrayList<>();
        for (String url : StringUtils.split(StringUtils.defaultString(settings.getLdapUrl()), " ,;")) {
            if (StringUtils.isNotBlank(url)) {
                urls.add(url.trim());
            }
        }
        return new LdapConnectionSettings(List.copyOf(urls), settings.isLdapAnonymous(),
                StringUtils.trimToNull(settings.getLdapBindDn()), settings.getLdapBindPassword(),
                settings.isLdapStartTls());
    }

    public boolean isConfigured() {
        return !urls.isEmpty() && (anonymous || (bindDn != null && StringUtils.isNotEmpty(password)));
    }

    @Override
    public String toString() {
        return "LdapConnectionSettings[urls=" + urls + ", anonymous=" + anonymous + ", bindDn=" + bindDn
                + ", startTls=" + startTls + "]";
    }
}
