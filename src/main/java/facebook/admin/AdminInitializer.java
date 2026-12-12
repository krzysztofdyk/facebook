package facebook.admin;

import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.account.AccountService;
import facebook.balance.Money;
import facebook.enums.AccountRole;
import facebook.enums.AccountStatus;
import facebook.enums.KeyStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

/**
 * Creates the first administrator. It never promotes an existing account, so registering the
 * expected login in advance gives an attacker nothing, and it refuses to run once an admin exists.
 */
@Service
@RequiredArgsConstructor
public class AdminInitializer {

    static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public void createFirstAdmin(String login, String password, String email) {
        if (accountRepository.existsByAccountRole(AccountRole.Admin)) {
            throw new IllegalStateException("An administrator already exists.");
        }
        if (isBlank(login) || isBlank(password) || isBlank(email)) {
            throw new IllegalStateException("ADMIN_LOGIN, ADMIN_PASSWORD and ADMIN_EMAIL are required.");
        }
        if (password.length() < MIN_PASSWORD_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalStateException("ADMIN_PASSWORD must have at least " + MIN_PASSWORD_LENGTH
                    + " characters and at most " + MAX_PASSWORD_BYTES + " bytes.");
        }
        if (accountRepository.existsByLoginIgnoreCase(login)) {
            throw new IllegalStateException("ADMIN_LOGIN is already taken. Existing accounts are never promoted; choose another login.");
        }
        accountService.validateEmail(email);

        accountRepository.save(Account.builder()
                .login(login)
                .password(passwordEncoder.encode(password))
                .email(AccountService.normalizeEmail(email))
                .firstName("Admin")
                .lastName("Admin")
                .keyStatus(KeyStatus.Active)
                .accountStatus(AccountStatus.Employee)
                .accountRole(AccountRole.Admin)
                .available(true)
                .balance(0L)
                .currency(Money.DEFAULT_CURRENCY)
                .build());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
