package io.github.connellite.proxy.config;

#if SPRING_BOOT_3
import org.hibernate.boot.Metadata;
import org.hibernate.boot.model.relational.SqlStringGenerationContext;
import org.hibernate.community.dialect.SQLiteDialect;
import org.hibernate.dialect.unique.CreateTableUniqueDelegate;
import org.hibernate.dialect.unique.UniqueDelegate;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.mapping.Table;
import org.hibernate.mapping.UniqueKey;

/**
 * Preserves table-level unique constraints in SQLite on Spring Boot 3 and native builds.
 * Hibernate 6.6's community SQLite dialect emits inline uniqueness for individual columns
 * but omits keys declared with {@code @Table(uniqueConstraints = ...)}, including keys
 * that reference just one column.
 *
 * <p>With {@code ddl-auto=update}, Hibernate treats even a newly created table as part of
 * a migration. {@link CreateTableUniqueDelegate} normally defers unique keys to a later
 * {@code ALTER TABLE} in that mode. SQLite cannot add or drop a constraint that way, so
 * we render all keys in the initial {@code CREATE TABLE} and suppress both alter commands.
 * For ordinary schema creation the delegate already handles inline and table keys.
 *
 * <p>Existing tables keep their current constraints. A missing key requires a separate
 * migration, for example a unique index after checking existing rows for duplicates.
 * The Hibernate 5 dialect used by Spring Boot 2 already emits keys at table creation.
 */
public class SqliteDialect extends org.hibernate.community.dialect.SQLiteDialect {

    private final UniqueDelegate unique = new CreateTableUniqueDelegate(this) {
        @Override
        public String getTableCreationUniqueConstraintsFragment(Table table, SqlStringGenerationContext context) {
            if (!context.isMigration()) {
                return super.getTableCreationUniqueConstraintsFragment(table, context);
            }
            StringBuilder constraints = new StringBuilder();
            table.getUniqueKeys().values().forEach(key -> appendUniqueConstraint(constraints, key));
            return constraints.toString();
        }

        @Override
        public String getAlterTableToAddUniqueKeyCommand(UniqueKey key, Metadata metadata,
                                                        SqlStringGenerationContext context) {
            return "";
        }

        @Override
        public String getAlterTableToDropUniqueKeyCommand(UniqueKey key, Metadata metadata,
                                                         SqlStringGenerationContext context) {
            return "";
        }
    };

    public SqliteDialect() {
    }

    public SqliteDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    public UniqueDelegate getUniqueDelegate() {
        return unique;
    }
}
#else
/** No-op placeholder for Spring Boot 2 builds. */
public final class SqliteDialect {
    private SqliteDialect() {
    }
}
#endif
