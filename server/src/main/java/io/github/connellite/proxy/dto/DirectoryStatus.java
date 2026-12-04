package io.github.connellite.proxy.dto;

import java.time.Instant;

/**
 * Health of the Kerberos/LDAP setup shown on the Directory tab.
 *
 * @param keytabReadable    the keytab file exists and can be read
 * @param keytabMessage     why it cannot be used, or null
 * @param domain            DNS-style domain from the base DN ({@code DC=corp,DC=example} → {@code corp.example})
 * @param lastLdapError     last LDAP failure, or null
 * @param lastLdapErrorAt   when it happened
 * @param lastLdapSuccessAt last successful LDAP operation
 */
public record DirectoryStatus(boolean keytabReadable, String keytabMessage, String domain,
                              String lastLdapError, Instant lastLdapErrorAt, Instant lastLdapSuccessAt) {
}
