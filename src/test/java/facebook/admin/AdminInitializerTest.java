package facebook.admin;

import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each test rolls back and works as if no administrator existed yet. */
@H2IntegrationTest
@Transactional
class AdminInitializerTest {

    private static final String PASSWORD = "long-enough-password";

    @Autowired
    private AdminInitializer initializer;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void removeAdmins() {
        accountRepository.findAll().stream()
                .filter(account -> account.getAccountRole() == AccountRole.Admin)
                .forEach(account -> account.setAccountRole(AccountRole.HR));
        accountRepository.flush();
    }

    @Test
    void createsAdminWithHashedPassword() {
        initializer.createFirstAdmin("root", PASSWORD, "root@example.com");

        Account admin = accountRepository.findByLogin("root").orElseThrow();
        assertEquals(AccountRole.Admin, admin.getAccountRole());
        assertTrue(passwordEncoder.matches(PASSWORD, admin.getPassword()));
    }

    @Test
    void worksOnlyOnce() {
        initializer.createFirstAdmin("root", PASSWORD, "root@example.com");

        assertThrows(IllegalStateException.class,
                () -> initializer.createFirstAdmin("second", PASSWORD, "second@example.com"));
        assertFalse(accountRepository.existsByLoginIgnoreCase("second"));
    }

    @Test
    void neverPromotesAccountRegisteredEarlierWithTheSameLogin() {
        Account squatter = new Account();
        squatter.setLogin("root");
        squatter.setFirstName("Eve");
        squatter.setLastName("Eve");
        squatter.setAccountRole(AccountRole.Technican);
        squatter.setKeyStatus(facebook.enums.KeyStatus.Active);
        squatter.setAvailable(true);
        accountRepository.saveAndFlush(squatter);

        assertThrows(IllegalStateException.class,
                () -> initializer.createFirstAdmin("root", PASSWORD, "root@example.com"));
        assertEquals(AccountRole.Technican, accountRepository.findByLogin("root").orElseThrow().getAccountRole());
        assertFalse(accountRepository.existsByAccountRole(AccountRole.Admin));
    }

    @Test
    void rejectsMissingOrWeakInput() {
        assertThrows(IllegalStateException.class, () -> initializer.createFirstAdmin(null, PASSWORD, "root@example.com"));
        assertThrows(IllegalStateException.class, () -> initializer.createFirstAdmin("root", "short", "root@example.com"));
        assertThrows(ResponseStatusException.class, () -> initializer.createFirstAdmin("root", PASSWORD, "not-an-email"));
        assertFalse(accountRepository.existsByAccountRole(AccountRole.Admin));
    }
}
