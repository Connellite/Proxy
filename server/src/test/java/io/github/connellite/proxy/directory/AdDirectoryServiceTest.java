package io.github.connellite.proxy.directory;

import com.unboundid.ldap.sdk.Attribute;
import com.unboundid.ldap.sdk.Filter;
import com.unboundid.ldap.sdk.SearchResultEntry;
import io.github.connellite.proxy.dto.AdUserRecord;
import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.service.SettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.ldap.support.LdapUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdDirectoryServiceTest {

    private static final String DOMAIN_SID = "S-1-5-21-1004336348-1177238915-682003330";
    private static final String USER_SID = DOMAIN_SID + "-1104";
    private static final String GROUP_SID = DOMAIN_SID + "-1201";
    private static final String USER_DN = "CN=Alice,OU=Staff,DC=corp,DC=example";
    private static final String BASE_DN = "DC=corp,DC=example";

    @Test
    void sidSurvivesBinaryRoundTrip() {
        byte[] binary = LdapUtils.convertStringSidToBinary(USER_SID);

        assertThat(LdapUtils.convertBinarySidToString(binary)).isEqualTo(USER_SID);
    }

    @Test
    void fillEscapesFilterValue() {
        assertThat(AdDirectoryService.fill("(cn={0})", "a*b(c)\\"))
                .isEqualTo("(cn=a\\2ab\\28c\\29\\5c)");
        assertThat(AdDirectoryService.fill("(objectClass=group)", null)).isEqualTo("(objectClass=group)");
    }

    @Test
    void primaryGroupSidUsesUserDomain() {
        AppSettings settings = new AppSettings();

        assertThat(AdDirectoryService.primaryGroupSid(USER_SID, "513", settings)).isEqualTo(DOMAIN_SID + "-513");
        assertThat(AdDirectoryService.primaryGroupSid(USER_SID, "x", settings)).isNull();
        assertThat(AdDirectoryService.primaryGroupSid(USER_SID, null, settings)).isNull();
        settings.setLdapExternalIdBinary(false);
        assertThat(AdDirectoryService.primaryGroupSid(USER_SID, "513", settings)).isNull();
    }

    @Test
    void domainFromBaseDn() {
        assertThat(AdDirectoryService.domain("DC=Corp,DC=Example")).isEqualTo("corp.example");
        assertThat(AdDirectoryService.domain("OU=Staff,DC=corp,DC=example")).isEqualTo("corp.example");
        assertThat(AdDirectoryService.domain("O=Acme")).isEqualTo("O=Acme");
        assertThat(AdDirectoryService.domain(" ")).isNull();
    }

    @Test
    void resolvesUserWithNestedAndPrimaryGroups() throws Exception {
        FakeLdap ldap = new FakeLdap();
        ldap.answer("(|(userPrincipalName=alice)(sAMAccountName=alice))", new SearchResultEntry(USER_DN, new Attribute[] {
                new Attribute("sAMAccountName", "alice"),
                new Attribute("objectSid", LdapUtils.convertStringSidToBinary(USER_SID)),
                new Attribute("primaryGroupID", "513")
        }));
        ldap.answer("(&(objectClass=group)(member:1.2.840.113556.1.4.1941:=" + USER_DN + "))",
                new SearchResultEntry("CN=Proxy SSH,OU=Groups,DC=corp,DC=example", new Attribute[] {
                        new Attribute("cn", "Proxy SSH"),
                        new Attribute("objectSid", LdapUtils.convertStringSidToBinary(GROUP_SID))
                }));
        AdDirectoryService service = new AdDirectoryService(settingsService(settings()), ldap);

        Optional<AdUserRecord> resolved = service.resolveUser("alice@CORP.EXAMPLE");

        assertThat(ldap.filters).hasSize(2);
        assertThat(resolved).isPresent();
        assertThat(resolved.get().username()).isEqualTo("alice");
        assertThat(resolved.get().externalName()).isEqualTo(USER_SID);
        assertThat(resolved.get().dn()).isEqualTo(USER_DN);
        assertThat(resolved.get().groupExternalNames()).containsExactlyInAnyOrder(GROUP_SID, DOMAIN_SID + "-513");
        assertThat(resolved.get().describeGroups())
                .isEqualTo("Proxy SSH (" + GROUP_SID + "), " + DOMAIN_SID + "-513");
    }

    @Test
    void userWithoutGroupsIsDescribedAsNone() {
        assertThat(new AdUserRecord("CN=A,DC=corp", "a", USER_SID, Set.of()).describeGroups()).isEqualTo("none");
    }

    @Test
    void otherRealmIsNotLookedUp() {
        FakeLdap ldap = new FakeLdap();
        AdDirectoryService service = new AdDirectoryService(settingsService(settings()), ldap);

        assertThat(service.resolveUser("alice@OTHER.EXAMPLE")).isEmpty();
        assertThat(service.resolveUser("alice/admin@CORP.EXAMPLE")).isEmpty();
        assertThat(ldap.filters).isEmpty();
    }

    @Test
    void ambiguousUserIsRejected() throws Exception {
        FakeLdap ldap = new FakeLdap();
        ldap.answer("(|(userPrincipalName=alice)(sAMAccountName=alice))",
                new SearchResultEntry("CN=A1,DC=corp,DC=example", new Attribute[0]),
                new SearchResultEntry("CN=A2,DC=corp,DC=example", new Attribute[0]));
        AdDirectoryService service = new AdDirectoryService(settingsService(settings()), ldap);

        assertThat(service.resolveUser("alice@CORP.EXAMPLE")).isEmpty();
        assertThat(ldap.filters).hasSize(1);
    }

    private static AppSettings settings() {
        AppSettings settings = new AppSettings();
        settings.setKrbRealm("CORP.EXAMPLE");
        settings.setLdapUrl("ldap://dc1.corp.example");
        settings.setLdapBaseDn(BASE_DN);
        return settings;
    }

    private static SettingsService settingsService(AppSettings settings) {
        SettingsService settingsService = mock(SettingsService.class);
        when(settingsService.get()).thenReturn(settings);
        return settingsService;
    }

    /** Answers searches by exact filter and records every filter it was asked for. */
    private static final class FakeLdap extends AdLdapClient {

        private final Map<Filter, List<SearchResultEntry>> answers = new LinkedHashMap<>();
        private final List<Filter> filters = new ArrayList<>();

        void answer(String filter, SearchResultEntry... entries) throws Exception {
            answers.put(Filter.create(filter), List.of(entries));
        }

        @Override
        public List<SearchResultEntry> search(LdapConnectionSettings settings, String baseDn, Filter filter,
                                              String... attributes) {
            assertThat(baseDn).isEqualTo(BASE_DN);
            filters.add(filter);
            return answers.getOrDefault(filter, List.of());
        }
    }
}
