package facebook.postgres;

import facebook.support.PostgresTestDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the unchanged files from db/manual on invented data. They name no schema, so the search path
 * made of this one schema keeps them away from everything else.
 */
@EnabledIfSystemProperty(named = "test.database", matches = "postgres")
class PostgresManualScriptsTest {

    private static final String SCHEMA = "scripts_test";
    private static final String CHECK = "01_check_before_migration.sql";
    private static final String MONEY = "02_migrate_money.sql";
    private static final String UNIQUE = "03_unique_accounts.sql";

    private Connection connection;
    private JdbcTemplate jdbc;

    @BeforeEach
    void createOldSchema() throws Exception {
        PostgresSchemas.createOld(SCHEMA);
        connection = PostgresTestDatabase.connect(SCHEMA);
        jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
        assertEquals(SCHEMA, jdbc.queryForObject("SHOW search_path", String.class));
    }

    @AfterEach
    void close() throws Exception {
        connection.close();
    }

    @Test
    void oldDatabaseIsConvertedAndThenAcceptedByTheApplication() throws Exception {
        insertOldData();

        run(CHECK);
        run(MONEY);
        run(UNIQUE);

        assertEquals(List.of(7_000L, 13_000L, 0L), longs("SELECT balance FROM account ORDER BY id"));
        assertEquals(List.of(3_000L, 5L, 7_000L, 900L), longs("SELECT amount FROM transfer ORDER BY id"));
        assertEquals(2, count("balance_operation WHERE type = 'OPENING'"));
        PostgresSchemas.startHibernate(SCHEMA, application -> {
            application.update("INSERT INTO balance_operation (account_id, type, amount, balance_after, currency, "
                    + "performed_by_account_id, performed_at) VALUES (1, 'ADMIN_ADJUSTMENT', 1, 7001, 'PLN', 1, now())");
            assertEquals(List.of(7_000L, 13_000L, 0L),
                    application.queryForList("SELECT balance FROM account ORDER BY id", Long.class));
        });
    }

    @Test
    void databaseAlreadyUsedByCurrentVersionIsConverted() throws Exception {
        insertMixedData();

        run(CHECK);
        run(MONEY);

        assertEquals(List.of(13_950L, 5_075L, 2_500L), longs("SELECT balance FROM account ORDER BY id"));
        assertEquals(List.of(3_000L, 1_075L), longs("SELECT amount FROM transfer ORDER BY id"));
        assertEquals(List.of(15_025L, 13_950L, 5_075L, 2_500L),
                longs("SELECT balance_after FROM balance_operation WHERE type <> 'OPENING' ORDER BY id"));
        assertEquals(0, count("account a WHERE balance <> (SELECT SUM(amount) FROM balance_operation o WHERE o.account_id = a.id)"));
    }

    @Test
    void checkScriptChangesNothing() throws Exception {
        insertMixedData();
        List<Map<String, Object>> before = everything();

        run(CHECK);

        assertEquals(before, everything());
    }

    @Test
    void secondRunIsRefusedAndChangesNothing() throws Exception {
        insertOldData();
        run(MONEY);
        List<Map<String, Object>> before = everything();

        assertTrue(failure(MONEY).contains("data_migration_pkey"));

        assertEquals(before, everything());
    }

    @Test
    void failedPreconditionRollsBackWholeScript() throws Exception {
        insertOldData();
        jdbc.update("UPDATE account SET balance = NULL WHERE id = 3");

        String error = failure(MONEY);

        assertTrue(error.contains("must_be_zero") && error.contains("accounts without a balance"), error);
        assertEquals(List.of(70L, 130L), longs("SELECT balance FROM account WHERE id < 3 ORDER BY id"));
        assertNothingLeftByMigration();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE account SET balance = 2501 WHERE id = 3",
            "UPDATE balance_operation SET balance_after = 1 WHERE account_id = 1 AND type = 'TRANSFER_OUT'",
            "UPDATE balance_operation SET currency = 'EUR' WHERE account_id = 1",
            "UPDATE balance_operation SET transfer_id = 99 WHERE account_id = 3",
            "UPDATE transfer SET amount = 1 WHERE id = 2"})
    void inconsistentDataStopsScriptWithoutChanges(String damage) throws Exception {
        insertMixedData();
        jdbc.update(damage);
        List<Map<String, Object>> before = everything();

        String error = failure(MONEY);

        assertTrue(error.contains("must_be_zero"), error);
        assertEquals(before, everything());
        assertNull(jdbc.queryForObject("SELECT to_regclass('data_migration')::text", String.class));
    }

    @Test
    void refusesToRunWhileTablesAreInUse() throws Exception {
        insertOldData();
        try (Connection application = PostgresTestDatabase.connect(SCHEMA); Statement statement = application.createStatement()) {
            application.setAutoCommit(false);
            statement.executeQuery("SELECT * FROM account").close();

            assertTrue(failure(MONEY).contains("could not obtain lock"));

            application.rollback();
        }
        assertNothingLeftByMigration();
    }

    @Test
    void trialRunWithRollbackLeavesNothing() throws Exception {
        insertOldData();
        String script = read(MONEY);

        execute(script.substring(0, script.lastIndexOf("COMMIT;")) + "ROLLBACK;");

        assertEquals(List.of(70L, 130L, 0L), longs("SELECT balance FROM account ORDER BY id"));
        assertNothingLeftByMigration();
    }

    @Test
    void uniqueScriptCanBeRepeatedAndBlocksOtherLetterCase() throws Exception {
        insertOldData();
        run(UNIQUE);
        run(UNIQUE);

        SQLException error = assertThrows(SQLException.class,
                () -> execute("INSERT INTO account (id, login, email) VALUES (9, 'ANNA', 'new@example.com')"));
        assertTrue(error.getMessage().contains("uk_account_login_lower"), error.getMessage());
        PostgresSchemas.startHibernate(SCHEMA, application -> assertEquals(4, application.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = current_schema() AND indexname LIKE 'uk_account%'", Integer.class)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"anna", "ANNA"})
    void uniqueScriptStopsOnDuplicatesWithoutChanges(String login) throws Exception {
        insertOldData();
        jdbc.update("INSERT INTO account (id, login, email) VALUES (9, ?, 'other@example.com')", login);

        assertTrue(failure(UNIQUE).contains("could not create unique index"));

        assertEquals(0, count("pg_indexes WHERE schemaname = current_schema() AND indexname LIKE 'uk_account%'"));
        assertEquals(4, count("account"));
    }

    private void insertOldData() {
        jdbc.update("INSERT INTO account (id, login, email, balance) VALUES (1, 'anna', 'a@example.com', 70), "
                + "(2, 'bob', 'b@example.com', 130), (3, 'cyd', 'c@example.com', 0)");
        jdbc.update("INSERT INTO transfer (id, amount, currency, from_account_id, to_account_id) VALUES "
                + "(1, 30, 'PLN', 1, 2), (2, 5, 'JPY', 1, 2), (3, 7, 'KWD', 1, 2), (4, 9, 'anything', 1, 2)");
    }

    /** Anna had 100 PLN and Bob 40 PLN. Then Anna got 50.25 from the admin and sent 10.75 to Bob. Cyd is new. */
    private void insertMixedData() {
        PostgresSchemas.startHibernate(SCHEMA, application -> { });
        jdbc.update("INSERT INTO account (id, login, email, balance, currency) VALUES (1, 'anna', 'a@example.com', 4050, NULL), "
                + "(2, 'bob', 'b@example.com', 1115, NULL), (3, 'cyd', 'c@example.com', 2500, 'EUR')");
        jdbc.update("INSERT INTO transfer (id, amount, currency, from_account_id, to_account_id) VALUES "
                + "(1, 30, 'PLN', 1, 2), (2, 1075, 'PLN', 1, 2)");
        jdbc.update("INSERT INTO balance_operation (account_id, type, amount, balance_after, currency, transfer_id, "
                + "performed_by_account_id, performed_at) VALUES "
                + "(1, 'ADMIN_ADJUSTMENT', 5025, 5125, 'PLN', NULL, 1, now()), (1, 'TRANSFER_OUT', -1075, 4050, 'PLN', 2, 1, now()), "
                + "(2, 'TRANSFER_IN', 1075, 1115, 'PLN', 2, 1, now()), (3, 'ADMIN_ADJUSTMENT', 2500, 2500, 'EUR', NULL, 1, now())");
    }

    private void assertNothingLeftByMigration() {
        assertNull(jdbc.queryForObject("SELECT to_regclass('data_migration')::text", String.class));
        assertNull(jdbc.queryForObject("SELECT to_regclass('balance_operation')::text", String.class));
        assertEquals(0, count("information_schema.columns WHERE table_schema = current_schema() "
                + "AND table_name = 'account' AND column_name = 'currency'"));
    }

    private List<Map<String, Object>> everything() {
        return jdbc.queryForList("SELECT to_jsonb(a)::text AS r FROM account a UNION ALL SELECT to_jsonb(t)::text FROM transfer t "
                + "UNION ALL SELECT to_jsonb(o)::text FROM balance_operation o ORDER BY 1");
    }

    private void run(String file) throws Exception {
        execute(read(file));
    }

    /** Like a client that is closed or rolled back after an error. */
    private String failure(String file) throws Exception {
        String message = assertThrows(SQLException.class, () -> run(file)).getMessage();
        execute("ROLLBACK");
        return message;
    }

    private static String read(String file) throws Exception {
        String script = Files.readString(Paths.get("db", "manual", file));
        assertFalse(script.toLowerCase().contains("public."));
        return script;
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private int count(String from) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + from, Integer.class);
    }

    private List<Long> longs(String query) {
        return jdbc.queryForList(query, Long.class);
    }
}
