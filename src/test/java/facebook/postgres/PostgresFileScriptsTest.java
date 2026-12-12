package facebook.postgres;

import facebook.support.PostgresTestDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the unchanged scripts 04 to 08 from db/manual on invented files, in a separate schema. */
@EnabledIfSystemProperty(named = "test.database", matches = "postgres")
class PostgresFileScriptsTest {

    private static final String SCHEMA = "file_scripts_test";
    private static final String CHECK = "04_check_files_before_migration.sql";
    private static final String MIGRATE = "05_migrate_files.sql";
    private static final String VERIFY = "06_verify_files.sql";
    private static final String ROLLBACK = "07_rollback_files.sql";
    private static final String CLEAN = "08_remove_old_files.sql";
    private static final byte[] BIG = new byte[3_000_000];
    private static final byte[] SMALL = {0, 1, 0};
    private static final byte[] NEW = {9, 0, 9};
    private static final byte[] XML = "<a>ąę</a>".getBytes(StandardCharsets.UTF_8);

    static {
        new Random(1).nextBytes(BIG);
    }

    private Connection connection;
    private JdbcTemplate jdbc;

    @BeforeEach
    void createOldFiles() throws Exception {
        PostgresSchemas.createOld(SCHEMA);
        connection = PostgresTestDatabase.connect(SCHEMA);
        jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
        assertEquals(SCHEMA, jdbc.queryForObject("SHOW search_path", String.class));
        removeLargeObjects();
        jdbc.update("INSERT INTO account (id, login) VALUES (1, 'anna'), (2, 'bob'), (3, 'cyd')");
        jdbc.update("INSERT INTO image (id, account_id, image_name, image_byte) VALUES (1, 1, 'big.png', lo_from_bytea(0, ?)), "
                + "(2, 2, 'small.png', lo_from_bytea(0, ?)), (3, 3, 'empty.png', NULL)", BIG, SMALL);
        jdbc.update("INSERT INTO xml (id, xml_name, xml_byte) VALUES (1, 'a.xml', lo_from_bytea(0, ?))", (Object) XML);
    }

    @AfterEach
    void close() throws Exception {
        execute("ROLLBACK");
        removeLargeObjects();
        connection.close();
    }

    @Test
    void filesAreCopiedAndOldOnesStay() throws Exception {
        List<Map<String, Object>> old = oldFiles();

        run(CHECK);
        assertEquals(old, oldFiles());
        run(MIGRATE);
        run(VERIFY);

        assertArrayEquals(BIG, image(1));
        assertArrayEquals(SMALL, image(2));
        assertNull(image(3));
        assertArrayEquals(XML, jdbc.queryForObject("SELECT xml_data FROM xml", byte[].class));
        assertEquals(old, oldFiles());
        assertEquals(3, largeObjects());
        assertSummary("image", "old_files=2, identical=2, changed=0, deleted=0, not_copied=0, missing=0, old_damaged=0");
        assertSummary("xml", "old_files=1, identical=1, changed=0, deleted=0, not_copied=0, missing=0, old_damaged=0");
    }

    @Test
    void fileUploadedBeforeMigrationIsNotOverwritten() throws Exception {
        startCurrentApplicationOnce();
        jdbc.update("UPDATE image SET image_data = ? WHERE id = 2", (Object) NEW);

        run(MIGRATE);

        assertArrayEquals(NEW, image(2));
        assertSummary("image", "old_files=2, identical=1, changed=1, deleted=0, not_copied=1, missing=0, old_damaged=0");
    }

    @Test
    void verificationShowsLaterChangesAndMissingFiles() throws Exception {
        run(MIGRATE);
        jdbc.update("UPDATE image SET image_data = ? WHERE id = 1", (Object) NEW);
        jdbc.update("DELETE FROM image WHERE id = 2");
        jdbc.update("UPDATE xml SET xml_data = NULL");

        assertSummary("image", "old_files=2, identical=0, changed=1, deleted=1, not_copied=0, missing=0, old_damaged=0");
        assertSummary("xml", "old_files=1, identical=0, changed=0, deleted=0, not_copied=0, missing=1, old_damaged=0");
    }

    @Test
    void missingOldContentStopsMigrationWithoutChanges() throws Exception {
        jdbc.queryForList("SELECT lo_unlink(xml_byte) FROM xml");

        assertTrue(failure(MIGRATE).contains("does not exist"));

        assertNull(jdbc.queryForObject("SELECT to_regclass('file_migration')::text", String.class));
        assertEquals(0, columns("image_data"));
    }

    @Test
    void secondRunIsRefused() throws Exception {
        run(MIGRATE);

        assertTrue(failure(MIGRATE).contains("data_migration_pkey"));

        assertArrayEquals(BIG, image(1));
    }

    @Test
    void migrationIsRefusedWhileTablesAreInUse() throws Exception {
        try (Connection application = PostgresTestDatabase.connect(SCHEMA); Statement statement = application.createStatement()) {
            application.setAutoCommit(false);
            statement.executeQuery("SELECT id FROM image").close();

            assertTrue(failure(MIGRATE).contains("could not obtain lock"));

            application.rollback();
        }
        assertEquals(0, columns("image_data"));
    }

    @Test
    void rollbackKeepsOldFilesAndWritesBackNewOnes() throws Exception {
        Long unchanged = jdbc.queryForObject("SELECT image_byte FROM image WHERE id = 1", Long.class);
        run(MIGRATE);
        changeFilesAsCurrentApplication();

        run(ROLLBACK);

        assertEquals(unchanged, jdbc.queryForObject("SELECT image_byte FROM image WHERE id = 1", Long.class));
        assertOldFormatHasCurrentFiles();

        run(MIGRATE);
        assertArrayEquals(NEW, image(2));
        assertArrayEquals(NEW, image(4));
    }

    @Test
    void rollbackWorksWithoutMigration() throws Exception {
        startCurrentApplicationOnce();
        changeFilesAsCurrentApplication();

        run(ROLLBACK);

        assertOldFormatHasCurrentFiles();
    }

    @Test
    void rollbackWorksAfterCleaning() throws Exception {
        run(MIGRATE);
        run(CLEAN);
        changeFilesAsCurrentApplication();

        run(ROLLBACK);

        assertOldFormatHasCurrentFiles();
    }

    @Test
    void cleaningRemovesOnlyMigratedOldFiles() throws Exception {
        run(MIGRATE);
        changeFilesAsCurrentApplication();
        jdbc.queryForList("SELECT lo_from_bytea(0, ?)", (Object) NEW);

        run(CLEAN);

        assertEquals(1, largeObjects());
        assertEquals(0, columns("image_byte") + columns("xml_byte"));
        assertArrayEquals(BIG, image(1));
        assertArrayEquals(NEW, image(2));
        startCurrentApplicationOnce();
        assertArrayEquals(BIG, image(1));
    }

    @Test
    void cleaningIsRefusedWhenSomethingWasNotMigrated() throws Exception {
        run(MIGRATE);
        jdbc.update("UPDATE image SET image_data = NULL WHERE id = 1");
        assertTrue(failure(CLEAN).contains("no new one"));

        jdbc.update("UPDATE image SET image_data = lo_get(image_byte) WHERE id = 1");
        jdbc.update("UPDATE image SET image_byte = lo_from_bytea(0, ?) WHERE id = 2", (Object) NEW);
        assertTrue(failure(CLEAN).contains("not migrated"));

        assertEquals(4, largeObjects());
        assertEquals(1, columns("image_byte"));
    }

    private static void startCurrentApplicationOnce() {
        PostgresSchemas.startHibernate(SCHEMA, application -> { });
    }

    /** Replaces image 2, adds image 4 and keeps image 1. */
    private void changeFilesAsCurrentApplication() {
        jdbc.update("UPDATE image SET image_data = ? WHERE id = 2", (Object) NEW);
        jdbc.update("INSERT INTO image (id, account_id, image_name, image_data) VALUES (4, 3, 'new.png', ?)", (Object) NEW);
    }

    private void assertOldFormatHasCurrentFiles() {
        assertArrayEquals(BIG, oldImage(1));
        assertArrayEquals(NEW, oldImage(2));
        assertArrayEquals(NEW, oldImage(4));
        assertArrayEquals(XML, jdbc.queryForObject("SELECT lo_get(xml_byte) FROM xml", byte[].class));
        assertEquals(0, columns("image_data") + columns("xml_data"));
    }

    private void assertSummary(String source, String expected) throws Exception {
        String script = read(VERIFY);
        String summary = script.substring(script.indexOf("WITH files"), script.indexOf("-- B."));
        Map<String, Object> row = jdbc.queryForList(summary).stream()
                .filter(each -> source.equals(each.get("source"))).findFirst().orElseThrow();
        assertEquals("{source=" + source + ", " + expected + "}", row.toString());
    }

    private byte[] image(long id) {
        return jdbc.queryForObject("SELECT image_data FROM image WHERE id = ?", byte[].class, id);
    }

    private byte[] oldImage(long id) {
        return jdbc.queryForObject("SELECT lo_get(image_byte) FROM image WHERE id = ?", byte[].class, id);
    }

    private List<Map<String, Object>> oldFiles() {
        return jdbc.queryForList("SELECT id, image_byte, md5(lo_get(image_byte)) FROM image UNION ALL "
                + "SELECT id, xml_byte, md5(lo_get(xml_byte)) FROM xml ORDER BY 1, 2");
    }

    /** Large objects belong to the whole test database, not to a schema. */
    private void removeLargeObjects() {
        jdbc.queryForList("SELECT lo_unlink(oid) FROM pg_largeobject_metadata");
    }

    private int largeObjects() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM pg_largeobject_metadata", Integer.class);
    }

    private int columns(String name) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_schema = current_schema() AND column_name = ?", Integer.class, name);
    }

    private void run(String file) throws Exception {
        execute(read(file));
    }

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
}
