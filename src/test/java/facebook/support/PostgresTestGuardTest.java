package facebook.support;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Needs no database, so it also runs with the H2 tests. */
class PostgresTestGuardTest {

    private static final String PARAMETERS = "?options=-c%20lock_timeout=10000&currentSchema=public";

    @Test
    void acceptsOnlyTheTestDatabase() {
        assertDoesNotThrow(() -> PostgresTestDatabase.requireAllowedUrl(
                "jdbc:postgresql://127.0.0.1:5433/facebook_test" + PARAMETERS));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "jdbc:postgresql://127.0.0.1:5432/facebook",
            "jdbc:postgresql://localhost:5432/facebook",
            "jdbc:postgresql://127.0.0.1:5432/facebook_test",
            "jdbc:postgresql://127.0.0.1:5433/facebook",
            "jdbc:postgresql://localhost:5433/facebook_test",
            "jdbc:postgresql://127.0.0.1:5433,127.0.0.1:5432/facebook_test",
            "jdbc:postgresql://127.0.0.1/facebook_test",
            "jdbc:postgresql:facebook",
            "jdbc:postgresql://127.0.0.1:5433/facebook_test"})
    void refusesEverythingElse(String url) {
        assertThrows(IllegalStateException.class, () -> PostgresTestDatabase.requireAllowedUrl(url));
        assertThrows(IllegalStateException.class, () -> PostgresTestDatabase.requireAllowedUrl(url + "&PGPORT=5432"));
        if (!url.equals("jdbc:postgresql://127.0.0.1:5433/facebook_test")) {
            assertThrows(IllegalStateException.class, () -> PostgresTestDatabase.requireAllowedUrl(url + PARAMETERS));
        }
    }

    @Test
    void refusesExtraParametersAndSchemas() {
        for (String extra : new String[]{"&PGPORT=5432", ",facebook", "&PGHOST=localhost"}) {
            assertThrows(IllegalStateException.class, () -> PostgresTestDatabase.requireAllowedUrl(
                    "jdbc:postgresql://127.0.0.1:5433/facebook_test" + PARAMETERS + extra));
        }
        assertThrows(IllegalStateException.class, () -> PostgresTestDatabase.url("a,public"));
    }
}
