package facebook.support;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

import javax.sql.DataSource;
import java.util.Map;

/** Points the application at postgresTest and checks its datasource before Hibernate can use it. */
public class PostgresTestInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private final String schema;

    public PostgresTestInitializer(String schema) {
        this.schema = schema;
    }

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("postgresTest", Map.of(
                "spring.datasource.url", PostgresTestDatabase.url(schema),
                "spring.datasource.driver-class-name", "org.postgresql.Driver",
                "spring.datasource.username", PostgresTestDatabase.USER,
                "spring.datasource.password", PostgresTestDatabase.password())));
        context.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (bean instanceof DataSource) {
                    PostgresTestDatabase.requireTestDatabase((DataSource) bean);
                }
                return bean;
            }
        });
    }
}
