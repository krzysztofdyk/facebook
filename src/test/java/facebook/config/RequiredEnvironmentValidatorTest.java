package facebook.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RequiredEnvironmentValidatorTest {

    @Test
    void acceptsCompleteConfiguration() {
        assertDoesNotThrow(() -> validate(complete()));
    }

    @Test
    void reportsAllMissingVariablesAtOnce() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "${DB_URL}")
                .withProperty("spring.mail.password", " ");

        InvalidEnvironmentException e = assertThrows(InvalidEnvironmentException.class, () -> validate(environment));

        assertEquals(List.of("DB_URL is not set", "DB_USERNAME is not set", "DB_PASSWORD is not set",
                "JWT_SECRET is not set", "MAIL_USERNAME is not set", "MAIL_PASSWORD is not set"), e.getProblems());
    }

    @Test
    void rejectsWeakJwtSecretWithoutRevealingIt() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[63]);
        for (String weak : List.of(shortKey, "not base64!")) {
            InvalidEnvironmentException e = assertThrows(InvalidEnvironmentException.class,
                    () -> validate(complete().withProperty("jwt.secret", weak)));
            assertFalse(e.getMessage().contains(weak));
        }
    }

    private static MockEnvironment complete() {
        return new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:h2:mem:x")
                .withProperty("spring.datasource.username", "user")
                .withProperty("spring.datasource.password", "password")
                .withProperty("jwt.secret", Base64.getEncoder().encodeToString(new byte[64]))
                .withProperty("spring.mail.username", "sender@example.com")
                .withProperty("spring.mail.password", "password");
    }

    private static void validate(MockEnvironment environment) {
        RequiredEnvironmentValidator validator = new RequiredEnvironmentValidator();
        validator.setEnvironment(environment);
        validator.postProcessBeanFactory(null);
    }
}
