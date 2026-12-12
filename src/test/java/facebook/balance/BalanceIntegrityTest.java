package facebook.balance;

import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.IllegalTransactionStateException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class BalanceIntegrityTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private BalanceOperationRepository operationRepository;
    @Autowired
    private BalanceService balanceService;
    @Autowired
    private MockMvc mockMvc;

    @Test
    void savingWholeAccountNeverWritesBalanceOrCurrency() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        Account account = users.reload(user);
        ReflectionTestUtils.setField(account, "balance", 999_999L);
        ReflectionTestUtils.setField(account, "currency", "EUR");
        account.setCity("Gdynia");

        accountRepository.save(account);

        Account saved = users.reload(user);
        assertEquals("Gdynia", saved.getCity());
        assertEquals(10_000L, saved.getBalance());
        assertEquals("PLN", saved.getCurrency());
    }

    @Test
    void balanceCannotChangeOutsideTransaction() {
        assertThrows(IllegalTransactionStateException.class,
                () -> balanceService.change(1L, "PLN", 1, BalanceOperationType.ADMIN_ADJUSTMENT, null, 1L));
    }

    @Test
    void adminAdjustmentIsTracedToAdmin() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        TestUser admin = users.create(AccountRole.Admin);

        adjust(admin, user, "0.50", 200);
        adjust(admin, user, "-100.50", 200);
        adjust(admin, user, "-0.01", 409);
        adjust(admin, user, "0.005", 400);
        adjust(admin, user, "0", 400);

        List<BalanceOperation> operations = operationRepository.findAllByAccountIdOrderById(user.id);
        assertEquals(2, operations.size());
        assertEquals(BalanceOperationType.ADMIN_ADJUSTMENT, operations.get(1).getType());
        assertEquals(-10_050L, operations.get(1).getAmount());
        assertEquals(0L, operations.get(1).getBalanceAfter());
        assertEquals(admin.id, operations.get(1).getPerformedByAccountId());
        assertEquals(0L, users.reload(user).getBalance());
    }

    @Test
    void registrationSetsCurrencyAndRecordsOpeningBalance() throws Exception {
        register("pln-user", "").andExpect(status().isOk());
        register("jpy-user", ",\"currency\":\"JPY\"").andExpect(status().isOk());
        register("bad-user", ",\"currency\":\"ABC\"").andExpect(status().isBadRequest());

        assertOpening("pln-user", "PLN", 10_000L);
        assertOpening("jpy-user", "JPY", 100L);
        assertTrue(accountRepository.findByLogin("bad-user").isEmpty());
    }

    @Test
    void apiReturnsDecimalBalanceWithCurrency() throws Exception {
        TestUser user = users.create(AccountRole.Technican, "EUR", 1_234);

        user.perform(get("/api/accounts/me"))
                .andExpect(jsonPath("$.balance").value(12.34))
                .andExpect(jsonPath("$.currency").value("EUR"));
    }

    private void adjust(TestUser admin, TestUser user, String money, int expectedStatus) throws Exception {
        admin.perform(put("/api/accounts/admin/{id}/balance", user.id), Map.of("money", money))
                .andExpect(status().is(expectedStatus));
    }

    private ResultActions register(String login, String extra) throws Exception {
        return mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"" + login + "@example.com\",\"login\":\""
                        + login + "\",\"password\":\"test-password\"" + extra + "}"));
    }

    private void assertOpening(String login, String currency, long balance) {
        Account account = accountRepository.findByLogin(login).orElseThrow();
        List<BalanceOperation> operations = operationRepository.findAllByAccountIdOrderById(account.getId());
        assertEquals(currency, account.getCurrency());
        assertEquals(balance, account.getBalance());
        assertEquals(1, operations.size());
        assertEquals(BalanceOperationType.OPENING, operations.get(0).getType());
        assertEquals(balance, operations.get(0).getBalanceAfter());
        assertEquals(account.getId(), operations.get(0).getPerformedByAccountId());
    }
}
