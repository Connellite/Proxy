package io.github.connellite.proxy.dto;

/**
 * AD group as listed for import.
 *
 * @param dn           entry DN
 * @param name         group {@code cn}
 * @param externalName group objectSid as {@code S-1-…}
 */
public record AdGroupRecord(String dn, String name, String externalName) {
}
