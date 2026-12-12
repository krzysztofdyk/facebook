package facebook.support;

import lombok.EqualsAndHashCode;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

import java.util.List;

/**
 * With -Ppostgres-test moves the integration tests from H2 to postgresTest. Otherwise it does
 * nothing, so {@link H2IntegrationTest} keeps its own protection.
 */
public class PostgresTestCustomizerFactory implements ContextCustomizerFactory {

    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass, List<ContextConfigurationAttributes> attributes) {
        return PostgresTestDatabase.isEnabled() ? new PostgresCustomizer() : null;
    }

    /** Equal instances let Spring reuse one context for many test classes. */
    @EqualsAndHashCode
    private static class PostgresCustomizer implements ContextCustomizer {

        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration configuration) {
            new PostgresTestInitializer("public").initialize(context);
        }
    }
}
