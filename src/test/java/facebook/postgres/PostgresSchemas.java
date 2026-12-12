package facebook.postgres;

import facebook.support.PostgresTestDatabase;
import facebook.support.PostgresTestInitializer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.Statement;
import java.util.function.Consumer;

/** Schemas of the test database, built by Hibernate in the same way as in the application. */
final class PostgresSchemas {

    private PostgresSchemas() {
    }

    /** The same as starting the application with ddl-auto=update. */
    static void startHibernate(String schema, Consumer<JdbcTemplate> check) {
        new ApplicationContextRunner()
                .withInitializer(context -> new PostgresTestInitializer(schema).initialize(context))
                .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class,
                        JdbcTemplateAutoConfiguration.class, HibernateJpaAutoConfiguration.class))
                .withUserConfiguration(Entities.class)
                .withPropertyValues("spring.jpa.hibernate.ddl-auto=update")
                .run(context -> {
                    if (context.getStartupFailure() != null) {
                        throw new AssertionError(context.getStartupFailure());
                    }
                    check.accept(context.getBean(JdbcTemplate.class));
                });
    }

    static void createCurrent(String schema) throws Exception {
        PostgresTestDatabase.recreateSchema(schema);
        startHibernate(schema, jdbc -> { });
    }

    /** Takes away what the version with balance_operation and later ones added. */
    static void createOld(String schema) throws Exception {
        createCurrent(schema);
        try (Connection connection = PostgresTestDatabase.connect(schema); Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE balance_operation, transfer_idempotency");
            statement.execute("ALTER TABLE account DROP COLUMN currency, DROP CONSTRAINT uk_account_login, DROP CONSTRAINT uk_account_email");
        }
    }

    @EntityScan("facebook")
    static class Entities {
    }
}
