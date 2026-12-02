package io.github.connellite.proxy.directory;

import com.unboundid.ldap.sdk.DN;
import com.unboundid.ldap.sdk.Filter;
import com.unboundid.ldap.sdk.LDAPException;
import com.unboundid.ldap.sdk.RDN;
import com.unboundid.ldap.sdk.SearchResultEntry;
import io.github.connellite.proxy.dto.AdGroupRecord;
import io.github.connellite.proxy.dto.AdUserRecord;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.DirectoryStatus;
import io.github.connellite.proxy.service.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ldap.support.LdapUtils;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * AD lookups for Kerberos SSH logins, admin UI logins and the group import dialog.
 * Membership is read live on each login; nothing here is cached except the connection pool.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdDirectoryService {

    private static final String GROUP_NAME_ATTRIBUTE = "cn";
    private static final String PRIMARY_GROUP_ID = "primaryGroupID";

    private final SettingsService settingsService;
    private final AdLdapClient ldap;

    private volatile String lastError;
    private volatile Instant lastErrorAt;
    private volatile Instant lastSuccessAt;

    /**
     * Finds the AD user for a Kerberos principal and collects the SIDs of its groups.
     * Empty when the principal is from another realm or matches no single user.
     *
     * @throws IllegalStateException when LDAP is not configured or a search fails
     */
    public Optional<AdUserRecord> resolveUser(String principal) {
        AppSettings settings = settingsService.get();
        if (!KerberosPrincipalNames.inRealm(principal, settings.getKrbRealm())) {
            log.info("Kerberos principal '{}' is not in realm {}", principal, settings.getKrbRealm());
            return Optional.empty();
        }
        String login = KerberosPrincipalNames.ldapLogin(principal, settings.isLdapStripRealm());
        if (login == null) {
            log.info("Kerberos principal '{}' is not a user login", principal);
            return Optional.empty();
        }
        return resolveLogin(settings, login);
    }

    /**
     * Same lookup as {@link #resolveUser} for a name typed on the admin UI login form:
     * {@code alice}, {@code alice@corp.example} or {@code CORP\alice}.
     *
     * @throws IllegalStateException when LDAP is not configured or a search fails
     */
    public Optional<AdUserRecord> resolveFormLogin(String username) {
        AppSettings settings = settingsService.get();
        String login = KerberosPrincipalNames.formLogin(username, settings.isLdapStripRealm());
        if (login == null) {
            return Optional.empty();
        }
        return resolveLogin(settings, login);
    }

    /**
     * Binds as the user to check the password.
     *
     * @throws IllegalStateException when AD cannot be reached (as opposed to a wrong password)
     */
    public boolean checkPassword(AdUserRecord user, String password) {
        try {
            boolean ok = ldap.checkPassword(LdapConnectionSettings.from(settingsService.get()), user.dn(), password);
            recordSuccess();
            return ok;
        } catch (LDAPException ex) {
            recordFailure(ex);
            throw new IllegalStateException("LDAP bind failed: " + ex.getMessage(), ex);
        }
    }

    private Optional<AdUserRecord> resolveLogin(AppSettings settings, String login) {
        String idAttribute = settings.getLdapExternalIdAttribute();
        String usernameAttribute = settings.getLdapUsernameAttribute();
        List<SearchResultEntry> users = search(settings, settings.getLdapUserFilter(), login,
                usernameAttribute, idAttribute, PRIMARY_GROUP_ID);
        if (users.size() != 1) {
            log.info("LDAP user filter matched {} entries for '{}'", users.size(), login);
            return Optional.empty();
        }
        SearchResultEntry user = users.get(0);
        String externalName = externalId(user, settings);
        String username = user.getAttributeValue(usernameAttribute);
        if (externalName == null || StringUtils.isBlank(username)) {
            log.info("LDAP user {} has no {} or {}", user.getDN(), idAttribute, usernameAttribute);
            return Optional.empty();
        }

        Set<String> groups = new LinkedHashSet<>();
        Map<String, String> groupNames = new HashMap<>();
        for (SearchResultEntry group : search(settings, settings.getLdapUserGroupsFilter(), user.getDN(),
                idAttribute, GROUP_NAME_ATTRIBUTE)) {
            String sid = externalId(group, settings);
            if (sid != null) {
                groups.add(sid);
                String name = StringUtils.trimToNull(group.getAttributeValue(GROUP_NAME_ATTRIBUTE));
                if (name != null) {
                    groupNames.put(sid, name);
                }
            }
        }
        String primaryGroup = primaryGroupSid(externalName, user.getAttributeValue(PRIMARY_GROUP_ID), settings);
        if (primaryGroup != null) {
            groups.add(primaryGroup);
        }
        return Optional.of(new AdUserRecord(user.getDN(), username.trim(), externalName, Set.copyOf(groups),
                Map.copyOf(groupNames)));
    }

    /** Groups matched by the group filter, sorted by name. */
    public List<AdGroupRecord> listGroups() {
        AppSettings settings = settingsService.get();
        return toGroups(search(settings, settings.getLdapGroupFilter(), null,
                GROUP_NAME_ATTRIBUTE, settings.getLdapExternalIdAttribute()), settings);
    }

    /** Groups matched by the group-by-name filter for {@code name}. */
    public List<AdGroupRecord> findGroupsByName(String name) {
        AppSettings settings = settingsService.get();
        return toGroups(search(settings, settings.getLdapGroupByNameFilter(), name,
                GROUP_NAME_ATTRIBUTE, settings.getLdapExternalIdAttribute()), settings);
    }

    public DirectoryStatus status() {
        return status(settingsService.get());
    }

    public DirectoryStatus status(AppSettings settings) {
        String keytabMessage = keytabProblem(settings.getKrbKeytabPath());
        return new DirectoryStatus(keytabMessage == null, keytabMessage, domain(settings.getLdapBaseDn()),
                lastError, lastErrorAt, lastSuccessAt);
    }

    /**
     * Binds with {@code candidate} (which may be unsaved) on a fresh connection and reads the base DN.
     */
    public DirectoryStatus test(AppSettings candidate) {
        try {
            requireBaseDn(candidate);
            ldap.verify(LdapConnectionSettings.from(candidate), candidate.getLdapBaseDn());
            recordSuccess();
        } catch (LDAPException | IllegalStateException ex) {
            recordFailure(ex);
        }
        return status(candidate);
    }

    private List<SearchResultEntry> search(AppSettings settings, String filterTemplate, String value,
                                           String... attributes) {
        requireBaseDn(settings);
        try {
            Filter filter = Filter.create(fill(filterTemplate, value));
            List<SearchResultEntry> entries = ldap.search(LdapConnectionSettings.from(settings),
                    settings.getLdapBaseDn(), filter, attributes);
            recordSuccess();
            return entries;
        } catch (LDAPException ex) {
            recordFailure(ex);
            throw new IllegalStateException("LDAP search failed: " + ex.getMessage(), ex);
        }
    }

    /** Replaces {@code {0}} with the value escaped for an LDAP filter (RFC 4515). */
    static String fill(String template, String value) {
        if (StringUtils.isBlank(template)) {
            throw new IllegalStateException("LDAP filter is empty");
        }
        return value == null ? template : template.replace("{0}", Filter.encodeValue(value));
    }

    static String externalId(SearchResultEntry entry, AppSettings settings) {
        String attribute = settings.getLdapExternalIdAttribute();
        if (settings.isLdapExternalIdBinary()) {
            byte[] value = entry.getAttributeValueBytes(attribute);
            return value == null || value.length == 0 ? null : LdapUtils.convertBinarySidToString(value);
        }
        return StringUtils.trimToNull(entry.getAttributeValue(attribute));
    }

    /**
     * The primary group ("Domain Users") is not listed in {@code member}; its SID is the user's domain SID
     * plus {@code primaryGroupID}.
     */
    static String primaryGroupSid(String userSid, String primaryGroupId, AppSettings settings) {
        if (!settings.isLdapExternalIdBinary() || StringUtils.isBlank(primaryGroupId) || userSid == null) {
            return null;
        }
        int rid = userSid.lastIndexOf('-');
        if (rid <= 0 || !StringUtils.isNumeric(primaryGroupId.trim())) {
            return null;
        }
        return userSid.substring(0, rid + 1) + primaryGroupId.trim();
    }

    private static List<AdGroupRecord> toGroups(List<SearchResultEntry> entries, AppSettings settings) {
        List<AdGroupRecord> groups = new ArrayList<>();
        for (SearchResultEntry entry : entries) {
            String sid = externalId(entry, settings);
            if (sid == null) {
                continue;
            }
            String name = StringUtils.defaultIfBlank(entry.getAttributeValue(GROUP_NAME_ATTRIBUTE), entry.getDN());
            groups.add(new AdGroupRecord(entry.getDN(), name, sid));
        }
        groups.sort(Comparator.comparing(AdGroupRecord::name, String.CASE_INSENSITIVE_ORDER));
        return groups;
    }

    /** {@code DC=corp,DC=example} → {@code corp.example}; other RDNs are ignored. */
    static String domain(String baseDn) {
        if (StringUtils.isBlank(baseDn)) {
            return null;
        }
        try {
            List<String> parts = new ArrayList<>();
            for (RDN rdn : new DN(baseDn).getRDNs()) {
                String[] names = rdn.getAttributeNames();
                if (names.length == 1 && "dc".equalsIgnoreCase(names[0])) {
                    parts.add(rdn.getAttributeValues()[0].toLowerCase(Locale.ROOT));
                }
            }
            return parts.isEmpty() ? baseDn : String.join(".", parts);
        } catch (LDAPException ex) {
            return baseDn;
        }
    }

    private static String keytabProblem(String keytabPath) {
        if (StringUtils.isBlank(keytabPath)) {
            return "Keytab path is not set";
        }
        Path path = Path.of(keytabPath.trim());
        if (!Files.isRegularFile(path)) {
            return "Keytab not found: " + path;
        }
        if (!Files.isReadable(path)) {
            return "Keytab is not readable: " + path;
        }
        return null;
    }

    private static void requireBaseDn(AppSettings settings) {
        if (StringUtils.isBlank(settings.getLdapBaseDn())) {
            throw new IllegalStateException("LDAP base DN is not set");
        }
    }

    private void recordSuccess() {
        lastSuccessAt = Instant.now();
        lastError = null;
        lastErrorAt = null;
    }

    private void recordFailure(Exception ex) {
        lastError = ex.getMessage();
        lastErrorAt = Instant.now();
        log.warn("LDAP: {}", ex.getMessage());
    }
}
