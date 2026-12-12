package facebook.jwt;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginAttemptLimiterTest {

    private Instant now = Instant.parse("2026-01-01T00:00:00Z");
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    });

    @Test
    void blocksAfterFiveFailuresUntilWindowEnds() {
        fail("1.1.1.1", "anna", 5);

        assertEquals(900, assertBlocked("1.1.1.1", "anna"));
        now = now.plus(Duration.ofMinutes(10));
        assertEquals(300, assertBlocked("1.1.1.1", "ANNA"));
        now = now.plus(Duration.ofMinutes(5));
        assertDoesNotThrow(() -> limiter.begin("1.1.1.1", "anna"));
    }

    @Test
    void attackerDoesNotBlockOwnerAtAnotherAddress() {
        fail("6.6.6.6", "anna", 5);

        assertBlocked("6.6.6.6", "anna");
        assertDoesNotThrow(() -> limiter.begin("1.1.1.1", "anna"));
    }

    @Test
    void successClearsEarlierFailures() {
        fail("1.1.1.1", "anna", 4);
        limiter.begin("1.1.1.1", "anna");
        limiter.succeeded("1.1.1.1", "anna");

        assertDoesNotThrow(() -> fail("1.1.1.1", "anna", 5));
    }

    @Test
    void limitsTryingManyLoginsFromOneAddress() {
        for (int i = 0; i < 50; i++) {
            limiter.begin("6.6.6.6", "login" + i);
        }

        assertBlocked("6.6.6.6", "another");
        assertDoesNotThrow(() -> limiter.begin("1.1.1.1", "another"));
    }

    private void fail(String address, String login, int times) {
        for (int i = 0; i < times; i++) {
            limiter.begin(address, login);
        }
    }

    private long assertBlocked(String address, String login) {
        return assertThrows(TooManyLoginAttemptsException.class, () -> limiter.begin(address, login)).getRetryAfterSeconds();
    }
}
