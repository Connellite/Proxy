package io.github.connellite.proxy.directory;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KerberosPrincipalNamesTest {

    @Test
    void splitsRealm() {
        assertThat(KerberosPrincipalNames.realm("alice@CORP.EXAMPLE")).isEqualTo("CORP.EXAMPLE");
        assertThat(KerberosPrincipalNames.withoutRealm("alice@CORP.EXAMPLE")).isEqualTo("alice");
        assertThat(KerberosPrincipalNames.realm("alice")).isNull();
        assertThat(KerberosPrincipalNames.realm("alice@")).isNull();
        assertThat(KerberosPrincipalNames.withoutRealm("alice")).isEqualTo("alice");
    }

    @Test
    void realmCheckIgnoresCaseAndAcceptsAnyWhenBlank() {
        assertThat(KerberosPrincipalNames.inRealm("alice@corp.example", "CORP.EXAMPLE")).isTrue();
        assertThat(KerberosPrincipalNames.inRealm("alice@OTHER.EXAMPLE", "CORP.EXAMPLE")).isFalse();
        assertThat(KerberosPrincipalNames.inRealm("alice", "CORP.EXAMPLE")).isFalse();
        assertThat(KerberosPrincipalNames.inRealm("alice@OTHER.EXAMPLE", " ")).isTrue();
    }

    @Test
    void ldapLoginRejectsServicePrincipals() {
        assertThat(KerberosPrincipalNames.ldapLogin("alice@CORP.EXAMPLE", true)).isEqualTo("alice");
        assertThat(KerberosPrincipalNames.ldapLogin("alice@CORP.EXAMPLE", false)).isEqualTo("alice@CORP.EXAMPLE");
        assertThat(KerberosPrincipalNames.ldapLogin("alice/admin@CORP.EXAMPLE", true)).isNull();
        assertThat(KerberosPrincipalNames.ldapLogin("@CORP.EXAMPLE", true)).isNull();
        assertThat(KerberosPrincipalNames.ldapLogin(null, true)).isNull();
    }

    @Test
    void formLoginAcceptsDownLevelAndUpnNames() {
        assertThat(KerberosPrincipalNames.formLogin(" alice ", true)).isEqualTo("alice");
        assertThat(KerberosPrincipalNames.formLogin("CORP\\alice", true)).isEqualTo("alice");
        assertThat(KerberosPrincipalNames.formLogin("alice@corp.example", true)).isEqualTo("alice");
        assertThat(KerberosPrincipalNames.formLogin("alice@corp.example", false)).isEqualTo("alice@corp.example");
        assertThat(KerberosPrincipalNames.formLogin("CORP\\", true)).isNull();
        assertThat(KerberosPrincipalNames.formLogin("CORP\\alice@corp", true)).isNull();
        assertThat(KerberosPrincipalNames.formLogin("alice/admin", true)).isNull();
        assertThat(KerberosPrincipalNames.formLogin(" ", true)).isNull();
    }

    @Test
    void servicePrincipalGetsRealmAppended() {
        assertThat(KerberosPrincipalNames.servicePrincipal("host/proxy.corp.example", "corp.example"))
                .isEqualTo("host/proxy.corp.example@CORP.EXAMPLE");
        assertThat(KerberosPrincipalNames.servicePrincipal("host/proxy@OTHER", "corp.example"))
                .isEqualTo("host/proxy@OTHER");
        assertThat(KerberosPrincipalNames.servicePrincipal("host/proxy", "")).isEqualTo("host/proxy");
        assertThat(KerberosPrincipalNames.servicePrincipal(" ", "corp.example")).isNull();
    }
}
