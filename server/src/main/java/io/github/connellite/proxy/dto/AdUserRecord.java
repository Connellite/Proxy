package io.github.connellite.proxy.dto;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * AD user found for a Kerberos principal.
 *
 * @param dn                 entry DN
 * @param username           value of the username attribute ({@code sAMAccountName} by default)
 * @param externalName       user objectSid as {@code S-1-…}
 * @param groupExternalNames SIDs of the user's groups, nested and primary included
 * @param groupNames         group {@code cn} by SID, for logs; the primary group has no entry
 */
public record AdUserRecord(String dn, String username, String externalName, Set<String> groupExternalNames,
                           Map<String, String> groupNames) {

    public AdUserRecord(String dn, String username, String externalName, Set<String> groupExternalNames) {
        this(dn, username, externalName, groupExternalNames, Map.of());
    }

    /** {@code Proxy SSH (S-1-…), S-1-…-513}, sorted; {@code none} when the user has no groups. */
    public String describeGroups() {
        if (groupExternalNames == null || groupExternalNames.isEmpty()) {
            return "none";
        }
        return groupExternalNames.stream()
                .map(sid -> {
                    String name = groupNames == null ? null : groupNames.get(sid);
                    return name == null ? sid : name + " (" + sid + ")";
                })
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
    }
}
