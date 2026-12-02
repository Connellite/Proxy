package io.github.connellite.proxy.dto;

import java.util.Set;

/**
 * AD user found for a Kerberos principal.
 *
 * @param dn                 entry DN
 * @param username           value of the username attribute ({@code sAMAccountName} by default)
 * @param externalName       user objectSid as {@code S-1-…}
 * @param groupExternalNames SIDs of the user's groups, nested and primary included
 */
public record AdUserRecord(String dn, String username, String externalName, Set<String> groupExternalNames) {
}
