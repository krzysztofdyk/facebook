package facebook.postgres;

import facebook.support.PostgresTestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What ddl-auto=update really does on PostgreSQL. */
@EnabledIfSystemProperty(named = "test.database", matches = "postgres")
class PostgresSchemaTest {

    private static final String SCHEMA = "schema_test";

    @Test
    void emptyDatabaseGetsWholeSchema() throws Exception {
        PostgresTestDatabase.recreateSchema(SCHEMA);

        PostgresSchemas.startHibernate(SCHEMA, jdbc -> {
            assertEquals(List.of("account", "balance_operation", "house", "image", "reservation", "transfer",
                    "transfer_idempotency", "xml"), jdbc.queryForList(
                    "SELECT table_name FROM information_schema.tables WHERE table_schema = current_schema() ORDER BY 1", String.class));
            assertEquals("bigint", type(jdbc, "account", "balance"));
            assertEquals("bigint", type(jdbc, "transfer", "amount"));
            assertEquals("bytea", type(jdbc, "image", "image_data"));
            assertEquals("bytea", type(jdbc, "xml", "xml_data"));
            assertEquals(List.of("uk_account_email", "uk_account_login", "uk_transfer_idempotency_account_key"), uniques(jdbc));
        });
    }

    @Test
    void secondStartKeepsDataAndConstraints() throws Exception {
        PostgresSchemas.createCurrent(SCHEMA);
        execute("INSERT INTO account (login, email, balance, currency) VALUES ('anna', 'anna@example.com', 1234, 'PLN')");

        PostgresSchemas.startHibernate(SCHEMA, jdbc -> {
            assertEquals(1234L, jdbc.queryForObject("SELECT balance FROM account WHERE login = 'anna'", Long.class));
            assertEquals(3, uniques(jdbc).size());
        });
    }

    @Test
    void oldDatabaseIsExtendedWithoutTouchingMoney() throws Exception {
        PostgresSchemas.createOld(SCHEMA);
        execute("INSERT INTO account (login, email, balance) VALUES ('anna', 'anna@example.com', 100)");

        PostgresSchemas.startHibernate(SCHEMA, jdbc -> {
            assertEquals(100L, jdbc.queryForObject("SELECT balance FROM account", Long.class));
            assertNull(jdbc.queryForObject("SELECT currency FROM account", String.class));
            assertEquals(3, uniques(jdbc).size());
        });
    }

    /** The reason for db/manual/03_unique_accounts.sql: the application starts, but without the protection. */
    @Test
    void duplicatesSilentlyLeaveDatabaseWithoutConstraint() throws Exception {
        PostgresSchemas.createOld(SCHEMA);
        execute("INSERT INTO account (login, email) VALUES ('anna', 'a@example.com'), ('anna', 'b@example.com')");

        PostgresSchemas.startHibernate(SCHEMA, jdbc -> assertEquals(
                List.of("uk_account_email", "uk_transfer_idempotency_account_key"), uniques(jdbc)));
    }

    private static void execute(String sql) throws Exception {
        try (Connection connection = PostgresTestDatabase.connect(SCHEMA); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String type(JdbcTemplate jdbc, String table, String column) {
        return jdbc.queryForObject("SELECT data_type FROM information_schema.columns WHERE table_schema = current_schema() "
                + "AND table_name = ? AND column_name = ?", String.class, table, column);
    }

    private static List<String> uniques(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT constraint_name FROM information_schema.table_constraints "
                + "WHERE table_schema = current_schema() AND constraint_type = 'UNIQUE' ORDER BY 1", String.class);
    }
}
