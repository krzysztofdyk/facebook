package facebook.migration;

import facebook.balance.Money;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ScriptException;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the real db/manual/02_migrate_money.sql on H2, without its LOCK TABLE, which H2 does not have.
 * H2 commits at every DDL statement, so rolling back the whole script is not covered here.
 */
class MoneyMigrationScriptTest {

    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void createOldSchema() {
        dataSource = new SingleConnectionDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL", "sa", "", true);
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE account (id bigint PRIMARY KEY, login varchar(255), balance bigint)");
        jdbc.execute("CREATE TABLE transfer (id bigint PRIMARY KEY, amount bigint, currency varchar(255), "
                + "from_account_id bigint, to_account_id bigint)");
    }

    @AfterEach
    void close() {
        dataSource.destroy();
    }

    @Test
    void convertsDatabaseThatOnlyOldApplicationUsed() throws Exception {
        jdbc.update("INSERT INTO account VALUES (1, 'a', 70), (2, 'b', 130), (3, 'c', 0)");
        jdbc.update("INSERT INTO transfer VALUES (1, 30, 'PLN', 1, 2), (2, 5, 'anything', 1, 2), (3, 7, NULL, 1, 2)");

        migrate();

        assertEquals(List.of(7_000L, 13_000L, 0L), longs("SELECT balance FROM account ORDER BY id"));
        assertEquals(3, count("account WHERE currency = 'PLN'"));
        assertEquals(List.of(3_000L, 500L, 700L), longs("SELECT amount FROM transfer ORDER BY id"));
        assertEquals(2, count("balance_operation WHERE type = 'OPENING' AND amount = balance_after"));
        assertBalancesMatchOperations();
    }

    @Test
    void convertsOldAccountsThatCurrentApplicationAlreadyUsed() throws Exception {
        createCurrentSchema();
        // Old: 1 had 100 PLN and 2 had 40 PLN. New: 3 was created later. 1 got 50.25 from the admin, then sent 10.75 to 2.
        jdbc.update("INSERT INTO account (id, login, balance, currency) VALUES (1, 'a', 4050, NULL), (2, 'b', 1115, NULL), (3, 'c', 2500, 'EUR')");
        jdbc.update("INSERT INTO transfer VALUES (1, 30, 'PLN', 1, 2), (2, 1075, 'PLN', 1, 2)");
        operation(1, "ADMIN_ADJUSTMENT", 5025, 5125, "PLN", null);
        operation(1, "TRANSFER_OUT", -1075, 4050, "PLN", 2L);
        operation(2, "TRANSFER_IN", 1075, 1115, "PLN", 2L);
        operation(3, "ADMIN_ADJUSTMENT", 2500, 2500, "EUR", null);

        migrate();

        assertEquals(List.of(13_950L, 5_075L, 2_500L), longs("SELECT balance FROM account ORDER BY id"));
        assertEquals(List.of(3_000L, 1_075L), longs("SELECT amount FROM transfer ORDER BY id"));
        assertEquals(List.of(5_025L, -1_075L, 1_075L, 2_500L),
                longs("SELECT amount FROM balance_operation WHERE type <> 'OPENING' ORDER BY id"));
        assertEquals(List.of(15_025L, 13_950L, 5_075L, 2_500L),
                longs("SELECT balance_after FROM balance_operation WHERE type <> 'OPENING' ORDER BY id"));
        assertEquals("EUR", jdbc.queryForObject("SELECT currency FROM account WHERE id = 3", String.class));
        assertBalancesMatchOperations();
    }

    @Test
    void usesTheSameDecimalPlacesAsTheApplicationForEveryCurrency() throws Exception {
        jdbc.update("INSERT INTO account VALUES (1, 'a', 1), (2, 'b', 1)");
        long id = 1;
        for (Currency currency : Currency.getAvailableCurrencies()) {
            jdbc.update("INSERT INTO transfer VALUES (?, 12, ?, 1, 2)", id++, currency.getCurrencyCode());
        }

        migrate();

        for (Map<String, Object> row : jdbc.queryForList("SELECT amount, currency FROM transfer")) {
            String currency = (String) row.get("currency");
            assertEquals(0, BigDecimal.valueOf(12).compareTo(Money.toMajor((Long) row.get("amount"), currency)), currency);
        }
    }

    @Test
    void secondRunIsRefusedAndChangesNothing() throws Exception {
        jdbc.update("INSERT INTO account VALUES (1, 'a', 70), (2, 'b', 130)");
        jdbc.update("INSERT INTO transfer VALUES (1, 30, 'PLN', 1, 2)");
        migrate();

        assertThrows(ScriptException.class, this::migrate);

        assertEquals(List.of(7_000L, 13_000L), longs("SELECT balance FROM account ORDER BY id"));
        assertEquals(List.of(3_000L), longs("SELECT amount FROM transfer"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE account SET balance = NULL WHERE id = 1",
            "UPDATE account SET balance = 2501 WHERE id = 3",
            "UPDATE balance_operation SET balance_after = 1 WHERE account_id = 1",
            "UPDATE balance_operation SET currency = 'EUR' WHERE account_id = 1",
            "UPDATE balance_operation SET transfer_id = 99 WHERE account_id = 3",
            "UPDATE transfer SET amount = 1 WHERE id = 2"})
    void stopsBeforeAnyChangeWhenDataIsInconsistent(String damage) throws Exception {
        createCurrentSchema();
        jdbc.update("INSERT INTO account (id, login, balance, currency) VALUES (1, 'a', 90, NULL), (2, 'b', 110, NULL), (3, 'c', 2500, 'EUR')");
        jdbc.update("INSERT INTO transfer VALUES (1, 30, 'PLN', 1, 2), (2, 10, 'PLN', 1, 2)");
        operation(1, "TRANSFER_OUT", -10, 90, "PLN", 2L);
        operation(2, "TRANSFER_IN", 10, 110, "PLN", 2L);
        operation(3, "ADMIN_ADJUSTMENT", 2500, 2500, "EUR", null);
        jdbc.update(damage);
        List<Map<String, Object>> accounts = jdbc.queryForList("SELECT * FROM account ORDER BY id");
        List<Map<String, Object>> transfers = jdbc.queryForList("SELECT * FROM transfer ORDER BY id");

        String error = assertThrows(ScriptException.class, this::migrate).getCause().getMessage();

        assertTrue(error.toLowerCase().contains("must_be_zero"), error);
        assertEquals(accounts, jdbc.queryForList("SELECT * FROM account ORDER BY id"));
        assertEquals(transfers, jdbc.queryForList("SELECT * FROM transfer ORDER BY id"));
    }

    private void createCurrentSchema() {
        jdbc.execute("ALTER TABLE account ADD COLUMN currency varchar(3)");
        jdbc.execute("CREATE TABLE balance_operation (id bigserial PRIMARY KEY, account_id bigint NOT NULL, amount bigint NOT NULL, "
                + "balance_after bigint NOT NULL, currency varchar(3) NOT NULL, performed_at timestamp NOT NULL, "
                + "performed_by_account_id bigint NOT NULL, transfer_id bigint, type varchar(30) NOT NULL)");
    }

    private void operation(long account, String type, long amount, long after, String currency, Long transfer) {
        jdbc.update("INSERT INTO balance_operation (account_id, type, amount, balance_after, currency, transfer_id, "
                + "performed_by_account_id, performed_at) VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                account, type, amount, after, currency, transfer, account);
    }

    private void migrate() throws Exception {
        String script = Files.readString(Paths.get("db/manual/02_migrate_money.sql"));
        String withoutLock = script.replaceFirst("(?m)^LOCK TABLE [^;]*;", "");
        assertTrue(withoutLock.length() < script.length());
        ScriptUtils.executeSqlScript(dataSource.getConnection(), new ByteArrayResource(withoutLock.getBytes()));
    }

    private void assertBalancesMatchOperations() {
        assertEquals(0, count("account a WHERE balance <> COALESCE((SELECT SUM(amount) FROM balance_operation o "
                + "WHERE o.account_id = a.id), 0)"));
    }

    private int count(String from) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + from, Integer.class);
    }

    private List<Long> longs(String query) {
        return jdbc.queryForList(query, Long.class);
    }
}
