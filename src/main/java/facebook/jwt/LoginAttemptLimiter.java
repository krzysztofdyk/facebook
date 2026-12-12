package facebook.jwt;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Limits failed logins per client address and login together, so a stranger who keeps failing
 * blocks only their own address and never the owner of the account. A second, higher limit per
 * address slows down trying many logins. Kept in memory: it is reset by a restart and counted
 * separately by every application instance.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES_PER_LOGIN = 5;
    static final int MAX_FAILURES_PER_ADDRESS = 50;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_ENTRIES = 100_000;

    private final Clock clock;
    private final Map<String, Failures> failures = new HashMap<>();

    @Autowired
    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Counts the attempt as failed before the password is checked, so that parallel requests cannot
     * slip past the limit. Call {@link #succeeded} to take it back.
     */
    public synchronized void begin(String address, String login) {
        long now = clock.millis();
        if (failures.size() >= MAX_ENTRIES) {
            failures.values().removeIf(entry -> entry.expiresAt <= now);
        }
        Failures byAddress = current(address, now);
        Failures byLogin = current(loginKey(address, login), now);
        if (byLogin.count >= MAX_FAILURES_PER_LOGIN) {
            throw tooMany(byLogin, now);
        }
        if (byAddress.count >= MAX_FAILURES_PER_ADDRESS) {
            throw tooMany(byAddress, now);
        }
        byLogin.count++;
        byAddress.count++;
    }

    public synchronized void succeeded(String address, String login) {
        failures.remove(loginKey(address, login));
        Failures byAddress = failures.get(address);
        if (byAddress != null && byAddress.count > 0) {
            byAddress.count--;
        }
    }

    private Failures current(String key, long now) {
        Failures entry = failures.get(key);
        if (entry == null || entry.expiresAt <= now) {
            entry = new Failures(now + WINDOW.toMillis());
            failures.put(key, entry);
        }
        return entry;
    }

    private static TooManyLoginAttemptsException tooMany(Failures entry, long now) {
        return new TooManyLoginAttemptsException(Math.max(1, (entry.expiresAt - now + 999) / 1000));
    }

    private static String loginKey(String address, String login) {
        String name = login == null ? "" : login.toLowerCase(Locale.ROOT);
        return address + " " + (name.length() > 100 ? name.substring(0, 100) : name);
    }

    @RequiredArgsConstructor
    private static class Failures {
        private final long expiresAt;
        private int count;
    }
}
