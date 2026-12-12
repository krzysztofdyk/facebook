package facebook.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reports every missing variable at once, before any bean (such as the datasource) is created.
 */
@Component
class RequiredEnvironmentValidator implements BeanFactoryPostProcessor, EnvironmentAware {

    static final int MIN_JWT_SECRET_BYTES = 64;

    private static final String JWT_PROPERTY = "jwt.secret";
    private static final Map<String, String> VARIABLE_BY_PROPERTY = new LinkedHashMap<>();

    static {
        VARIABLE_BY_PROPERTY.put("spring.datasource.url", "DB_URL");
        VARIABLE_BY_PROPERTY.put("spring.datasource.username", "DB_USERNAME");
        VARIABLE_BY_PROPERTY.put("spring.datasource.password", "DB_PASSWORD");
        VARIABLE_BY_PROPERTY.put(JWT_PROPERTY, "JWT_SECRET");
        VARIABLE_BY_PROPERTY.put("spring.mail.username", "MAIL_USERNAME");
        VARIABLE_BY_PROPERTY.put("spring.mail.password", "MAIL_PASSWORD");
    }

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problems = new ArrayList<>();
        VARIABLE_BY_PROPERTY.forEach((property, variable) -> {
            String value = resolve(property);
            if (value == null || value.isBlank()) {
                problems.add(variable + " is not set");
            } else if (JWT_PROPERTY.equals(property) && !isStrongKey(value)) {
                problems.add(variable + " must be Base64 of at least " + MIN_JWT_SECRET_BYTES + " random bytes");
            }
        });
        if (!problems.isEmpty()) {
            throw new InvalidEnvironmentException(problems);
        }
    }

    private String resolve(String property) {
        try {
            return environment.getProperty(property);
        } catch (IllegalArgumentException unresolvedPlaceholder) {
            return null;
        }
    }

    private static boolean isStrongKey(String value) {
        try {
            return Base64.getDecoder().decode(value).length >= MIN_JWT_SECRET_BYTES;
        } catch (IllegalArgumentException notBase64) {
            return false;
        }
    }
}
