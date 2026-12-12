package facebook.support;

import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * The only PostgreSQL that tests may use: the container postgresTest. The address is fixed here and
 * cannot be changed by variables or .env. Every connection is checked before anything is written.
 */
public final class PostgresTestDatabase {

    public static final String USER = "facebook_test";
    private static final String DATABASE = "facebook_test";
    private static final String ADDRESS = "jdbc:postgresql://127.0.0.1:5433/" + DATABASE;
    /** The schema is the whole search path, so a table missing in it is never taken from another one. */
    private static final String PARAMETERS = "?options=-c%20lock_timeout=10000&currentSchema=";
    private static final Pattern ALLOWED_URL = Pattern.compile(Pattern.quote(ADDRESS + PARAMETERS) + "[a-z_]+");
    private static final Path SECRETS = Paths.get(".env.postgres-test");
    private static final Path REPORT = Paths.get("target", "postgres-test-connections.txt");

    private PostgresTestDatabase() {
    }

    public static boolean isEnabled() {
        return "postgres".equals(System.getProperty("test.database"));
    }

    public static String url(String schema) {
        String url = ADDRESS + PARAMETERS + schema;
        requireAllowedUrl(url);
        return url;
    }

    public static String password() {
        return secret("TEST_DB_PASSWORD");
    }

    public static Connection connect(String schema) throws SQLException {
        Connection connection = DriverManager.getConnection(url(schema), USER, password());
        requireTestDatabase(connection, "test code");
        return connection;
    }

    public static void recreateSchema(String schema) throws SQLException {
        try (Connection connection = connect(schema); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            statement.execute("CREATE SCHEMA " + schema);
        }
    }

    /** Looks at the address first, so a wrong datasource is refused without connecting to it. */
    public static void requireTestDatabase(DataSource dataSource) {
        if (!(dataSource instanceof HikariDataSource)) {
            throw new IllegalStateException("Refused: unknown datasource type.");
        }
        HikariDataSource hikari = (HikariDataSource) dataSource;
        if (hikari.getDataSourceClassName() != null || hikari.getDataSourceJNDI() != null) {
            throw new IllegalStateException("Refused: the datasource is not configured by its address.");
        }
        requireAllowedUrl(hikari.getJdbcUrl());
        try (Connection connection = hikari.getConnection()) {
            requireTestDatabase(connection, "application");
        } catch (SQLException e) {
            throw new IllegalStateException("The container postgresTest is not available.", e);
        }
    }

    static void requireAllowedUrl(String url) {
        if (url == null || !ALLOWED_URL.matcher(url).matches()) {
            throw new IllegalStateException("Refused: tests may only use " + ADDRESS);
        }
    }

    private static void requireTestDatabase(Connection connection, String client) throws SQLException {
        requireAllowedUrl(connection.getMetaData().getURL());
        try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(
                "SELECT current_database(), current_user, current_setting('server_version'), "
                        + "(SELECT system_identifier::text FROM pg_control_system()), "
                        + "EXISTS (SELECT 1 FROM pg_database WHERE datname = 'facebook'), current_setting('search_path')")) {
            row.next();
            if (!DATABASE.equals(row.getString(1)) || !USER.equals(row.getString(2))
                    || !secret("TEST_DB_SYSTEM_ID").equals(row.getString(4)) || row.getBoolean(5)) {
                throw new IllegalStateException("Refused: this is not the server postgresTest.");
            }
            report(String.format("%s client=%s address=%s database=%s user=%s search_path=%s server=%s system_id=%s%n",
                    LocalDateTime.now(), client, ADDRESS, row.getString(1), row.getString(2), row.getString(6),
                    row.getString(3).split(" ")[0], row.getString(4)));
        }
    }

    private static void report(String line) {
        try {
            Files.createDirectories(REPORT.getParent());
            Files.writeString(REPORT, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String secret(String name) {
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(SECRETS)) {
            properties.load(input);
        } catch (IOException e) {
            throw new IllegalStateException("Missing file " + SECRETS + " with the settings of postgresTest.", e);
        }
        String value = properties.getProperty(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is missing in " + SECRETS);
        }
        return value;
    }
}
