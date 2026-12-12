package facebook.access;

import facebook.account.Account;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountPrincipalTest {

    @ParameterizedTest
    @CsvSource({"Technican, 0, ROLE_USER", "HR, 1, ROLE_USER", "Admin, 2, ROLE_ADMIN"})
    void mapsRolesAndKeepsStoredNumbers(AccountRole role, int storedNumber, String authority) {
        Account account = new Account();
        account.setId(7L);
        account.setLogin("user");
        account.setPassword("hash");
        account.setAccountRole(role);
        account.setKeyStatus(KeyStatus.Active);

        AccountPrincipal principal = new AccountPrincipal(account);

        assertEquals(storedNumber, role.ordinal());
        assertEquals(7L, principal.getAccountId());
        assertTrue(principal.isEnabled());
        assertEquals("[" + authority + "]", principal.getAuthorities().toString());
    }
}
