package io.github.connellite.proxy.service;

import io.github.connellite.proxy.dto.AppSettings;
import io.github.connellite.proxy.dto.AuthenticatedSession;
import io.github.connellite.proxy.model.ProxyGroup;
import io.github.connellite.proxy.model.SftpAccess;
import io.github.connellite.proxy.proxy.ssh.sftp.SftpGrant;
import io.github.connellite.proxy.repository.ProxyGroupRepository;
import io.github.connellite.proxy.repository.ProxyUserRepository;
import io.github.connellite.proxy.repository.SftpAccessRepository;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SftpGroupAccessTest {

    @TempDir
    Path temp;

    private final SftpAccessRepository personal = mock(SftpAccessRepository.class);
    private final ProxyGroupRepository groups = mock(ProxyGroupRepository.class);
    private final SettingsService settings = mock(SettingsService.class);
    private final SftpAccessService service = new SftpAccessService(personal, mock(ProxyUserRepository.class),
            groups, settings);
    private final AuthenticatedSession domain = new AuthenticatedSession("alice", "alice", 0, 0, 0,
            Set.of("s-1", "S-2"));

    @Test
    void personalWinsUntilRemovedAndLocalUsersNeverInherit() throws IOException {
        ProxyGroup group = group(1, 0);
        when(groups.findBySshAccessTrue()).thenReturn(List.of(group));
        SftpAccess access = new SftpAccess();
        Path home = Files.createDirectory(temp.resolve("home"));
        access.setRootPath(home.toString());
        when(personal.findById("alice")).thenReturn(Optional.of(access));
        assertThat(service.findGrant(domain)).contains(new SftpGrant(home, false));
        Files.delete(home);
        assertThat(service.findGrant(domain)).isEmpty();
        when(personal.findById("alice")).thenReturn(Optional.empty());
        assertThat(service.findGrant(domain)).contains(new SftpGrant(temp.resolve("1"), true));
        assertThat(service.findGrant(new AuthenticatedSession("bob", "bob", 0, 0, 0, Set.of()))).isEmpty();
    }

    @Test
    void priorityThenLowestIdAndNoFallbackForMissingDirectory() throws IOException {
        ProxyGroup first = group(1, 5);
        ProxyGroup second = group(2, 10);
        second.setSftpReadOnly(false);
        when(groups.findBySshAccessTrue()).thenReturn(List.of(group(3, 100), second, first));
        assertThat(service.findGrant(domain)).contains(new SftpGrant(temp.resolve("2"), false));
        first.setSftpPriority(10);
        assertThat(service.findGrant(domain)).contains(new SftpGrant(temp.resolve("1"), true));
        Files.delete(temp.resolve("1"));
        assertThat(service.findGrant(domain)).isEmpty();
    }

    @Test
    void requiresActiveGroupAndProxyAndPreservesSettingsWhileDisabled() throws IOException {
        AppSettings config = new AppSettings();
        config.setSshEnabled(false);
        when(settings.get()).thenReturn(config);
        ProxyGroup group = group(1, 0);
        when(groups.findById(1L)).thenReturn(Optional.of(group));
        when(groups.findBySshAccessTrue()).thenAnswer(call -> group.isSshAccess() ? List.of(group) : List.of());
        assertThatThrownBy(() -> service.saveGroup(1, temp.toString(), false, 5))
                .isInstanceOf(IllegalStateException.class);
        config.setSshEnabled(true);
        assertThatThrownBy(() -> service.saveGroup(99, temp.toString(), false, 5))
                .isInstanceOf(IllegalArgumentException.class);
        service.saveGroup(1, temp.toString(), false, 5);
        group.setSshAccess(false);
        assertThatThrownBy(() -> service.saveGroup(1, temp.toString(), true, 10))
                .isInstanceOf(IllegalStateException.class);
        assertThat(service.findGrant(domain)).isEmpty();
        group.setSshAccess(true);
        assertThat(service.findGrant(domain)).contains(new SftpGrant(temp.toRealPath(), false));
        assertThat(group.getSftpPriority()).isEqualTo(5);
        service.saveGroup(1, "", false, 0);
        assertThat(service.findGrant(domain)).isEmpty();
    }

    private ProxyGroup group(long id, int priority) throws IOException {
        ProxyGroup group = new ProxyGroup();
        group.setId(id);
        group.setExternalName("S-" + id);
        group.setSshAccess(true);
        group.setSftpPriority(priority);
        group.setSftpReadOnly(true);
        group.setSftpRootPath(Files.createDirectory(temp.resolve(Long.toString(id))).toString());
        return group;
    }

    @Test
    void updatesExistingSqliteGroupsWithoutGrantingAccess() throws Exception {
        String url = "jdbc:sqlite:" + temp.resolve("groups.db");
        try (var connection = DriverManager.getConnection(url); var sql = connection.createStatement()) {
            sql.execute("CREATE TABLE PROXY_GROUPS (ID INTEGER PRIMARY KEY, NAME VARCHAR(256), "
                    + "EXTERNAL_NAME VARCHAR(256) UNIQUE, SSH_ACCESS CHAR(1), UI_ACCESS CHAR(1), "
                    + "CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP)");
            sql.execute("INSERT INTO PROXY_GROUPS VALUES (1, 'Dev', 'S-1', 'T', 'F', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)");
        }
        try (var factory = new Configuration().addAnnotatedClass(ProxyGroup.class)
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.dialect_resolvers", "io.github.connellite.proxy.config.SqliteDialectResolver")
                .setProperty("hibernate.hbm2ddl.auto", "update")
                .setProperty("hibernate.cache.use_second_level_cache", "false")
                .buildSessionFactory();
             var session = factory.openSession()) {
            ProxyGroup group = session.find(ProxyGroup.class, 1L);
            assertThat(group.isSshAccess()).isTrue();
            assertThat(group.getSftpRootPath()).isNull();
            assertThat(group.isSftpReadOnly()).isFalse();
            assertThat(group.getSftpPriority()).isZero();
        }
    }
}
