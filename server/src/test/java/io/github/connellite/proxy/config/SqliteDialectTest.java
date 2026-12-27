package io.github.connellite.proxy.config;

import io.github.connellite.proxy.model.ProxyUser;
import io.github.connellite.proxy.model.RelayRoute;
import io.github.connellite.proxy.model.Role;
import io.github.connellite.proxy.model.SiteAllow;
import io.github.connellite.proxy.model.SiteHeader;
import io.github.connellite.proxy.model.SshUserKey;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqliteDialectTest {

    @TempDir
    Path temp;

    @Test
    void updateCreatesSingleAndCompositeKeysThroughDialectDiscovery() throws SQLException {
        String url = "jdbc:sqlite:" + temp.resolve("keys.db");
        try (SessionFactory factory = update(url);
             Connection db = DriverManager.getConnection(url)) {
            var dialect = factory.unwrap(SessionFactoryImplementor.class).getJdbcServices().getDialect();
#if SPRING_BOOT_4
            assertThat(dialect).isExactlyInstanceOf(SqliteDialect.class);
#else
            assertThat(dialect).isExactlyInstanceOf(org.sqlite.hibernate.dialect.SQLiteDialect.class);
#endif
            assertUniqueKey(db, "RELAY_ROUTE", "NAME");
            assertUniqueKey(db, "SITE_ALLOW", "ROUTE_ID,CIDR");
            assertUniqueKey(db, "SITE_HEADER", "ROUTE_ID,NAME");
            assertUniqueKey(db, "SSH_USER_KEY", "USR_ID,FINGERPRINT");
        }
    }

    @Test
    void redirectIsOptInForExistingAndNewSites() throws SQLException {
        String url = "jdbc:sqlite:" + temp.resolve("sites.db");
        try (Connection db = DriverManager.getConnection(url);
             var sql = db.createStatement()) {
            sql.execute("create table RELAY_ROUTE (ID integer primary key, NAME text unique, MODE text,"
                    + " UPSTREAM_HOST text, UPSTREAM_PORT integer, ANSWER_ADDRESS text, ENABLED char default 'T')");
            sql.executeUpdate("insert into RELAY_ROUTE (ID, NAME, MODE) values (1, 'old.test', 'HTTPS')");
        }
        try (SessionFactory factory = update(url);
             var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            RelayRoute existing = session.find(RelayRoute.class, 1L);
            assertThat(existing.isProxyRedirect()).isFalse();
            existing.setProxyRedirect(true);
            transaction.commit();
        }
        try (SessionFactory factory = update(url);
             var session = factory.openSession()) {
            assertThat(session.find(RelayRoute.class, 1L).isProxyRedirect()).isTrue();
            assertThat(new RelayRoute().isProxyRedirect()).isFalse();
        }
    }

    @Test
    void repeatedUpdatePreservesRowsAndEnforcesUniquenessPerRoute() throws SQLException {
        String url = "jdbc:sqlite:" + temp.resolve("restart.db");
        try (SessionFactory ignored = update(url);
             Connection db = DriverManager.getConnection(url);
             var sql = db.createStatement()) {
            sql.executeUpdate("insert into RELAY_ROUTE (ID, NAME, MODE) values (1, 'a.test', 'HTTPS'), (2, 'b.test', 'HTTPS')");
            sql.executeUpdate("insert into SITE_ALLOW (ROUTE_ID, CIDR) values (1, '192.0.2.0/24')");
        }
        try (SessionFactory ignored = update(url);
             Connection db = DriverManager.getConnection(url);
             var sql = db.createStatement()) {
            sql.executeUpdate("insert into SITE_ALLOW (ROUTE_ID, CIDR) values (2, '192.0.2.0/24')");
            assertThatThrownBy(() -> sql.executeUpdate(
                    "insert into SITE_ALLOW (ROUTE_ID, CIDR) values (1, '192.0.2.0/24')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("UNIQUE constraint failed");
            assertThatThrownBy(() -> sql.executeUpdate(
                    "insert into RELAY_ROUTE (NAME, MODE) values ('a.test', 'HTTPS')"))
                    .isInstanceOf(SQLException.class).hasMessageContaining("UNIQUE constraint failed");
        }
    }

    private static SessionFactory update(String url) {
        return new Configuration()
                .addAnnotatedClass(RelayRoute.class)
                .addAnnotatedClass(SiteAllow.class)
                .addAnnotatedClass(SiteHeader.class)
                .addAnnotatedClass(SshUserKey.class)
                .addAnnotatedClass(ProxyUser.class)
                .addAnnotatedClass(Role.class)
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.hbm2ddl.auto", "update")
                .setProperty("hibernate.cache.use_second_level_cache", "false")
                .buildSessionFactory();
    }

    private static void assertUniqueKey(Connection db, String table, String columns) throws SQLException {
        try (var query = db.prepareStatement("""
                select group_concat(c.name order by c.seqno)
                from pragma_index_list(?) i join pragma_index_info(i.name) c
                where i.[unique] = 1 and i.origin = 'u'
                group by i.name
                """)) {
            query.setString(1, table);
            try (var rows = query.executeQuery()) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).as("Unique key on %s", table).isEqualTo(columns);
                assertThat(rows.next()).isFalse();
            }
        }
    }
}
