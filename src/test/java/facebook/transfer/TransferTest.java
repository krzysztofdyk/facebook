package facebook.transfer;

import facebook.account.AccountRepository;
import facebook.balance.BalanceOperation;
import facebook.balance.BalanceOperationRepository;
import facebook.balance.BalanceOperationType;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Every user starts with 100.00 PLN unless stated otherwise. Balances are read in minor units. */
@H2IntegrationTest
class TransferTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private TransferRepository transferRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private BalanceOperationRepository operationRepository;
    @Autowired
    private TransactionTemplate transaction;

    private TestUser sender;
    private TestUser receiver;
    private TestUser stranger;
    private TestUser admin;

    @BeforeEach
    void createUsers() throws Exception {
        sender = users.create(AccountRole.Technican);
        receiver = users.create(AccountRole.HR);
        stranger = users.create(AccountRole.Technican);
        admin = users.create(AccountRole.Admin);
    }

    @Test
    void validTransferMovesMoneyAndLeavesTrace() throws Exception {
        send(sender, receiver, "30.25", "PLN").andExpect(status().isCreated());

        assertBalances(6_975, 13_025);
        Transfer transfer = transferRepository.findAllByParty(sender.id).get(0);
        assertEquals(3_025L, transfer.getAmount());
        BalanceOperation out = operationRepository.findAllByAccountIdOrderById(sender.id).get(0);
        assertOperation(out, BalanceOperationType.TRANSFER_OUT, -3_025, 6_975, transfer.getId(), sender.id);
        BalanceOperation in = operationRepository.findAllByAccountIdOrderById(receiver.id).get(0);
        assertOperation(in, BalanceOperationType.TRANSFER_IN, 3_025, 13_025, transfer.getId(), sender.id);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1", "-500", "10.755", "0.001", "1e30"})
    void rejectsInvalidAmount(String amount) throws Exception {
        send(sender, receiver, amount, "PLN").andExpect(status().isBadRequest());

        assertNothingHappened();
    }

    @Test
    void rejectsMissingAmountCurrencyOrReceiver() throws Exception {
        for (String missing : List.of("amount", "currency", "toAccountId")) {
            Map<String, Object> body = body(receiver.id, "10", "PLN");
            body.remove(missing);
            sender.perform(post("/transfers/{id}", sender.id), body).andExpect(status().isBadRequest());
        }
        assertNothingHappened();
    }

    @Test
    void rejectsTransferAboveBalanceButAllowsWholeBalance() throws Exception {
        send(sender, receiver, "100.01", "PLN").andExpect(status().isConflict());
        assertNothingHappened();

        send(sender, receiver, "100", "PLN").andExpect(status().isCreated());
        assertBalances(0, 20_000);
    }

    @Test
    void nobodySendsFromForeignAccount() throws Exception {
        for (TestUser attacker : new TestUser[]{stranger, receiver, admin}) {
            attacker.perform(post("/transfers/{id}", sender.id), body(attacker.id, "10", "PLN"))
                    .andExpect(status().isForbidden());
        }
        assertNothingHappened();
    }

    @Test
    void senderInBodyIsIgnored() throws Exception {
        Map<String, Object> body = body(receiver.id, "10", "PLN");
        body.put("fromAccountId", stranger.id);

        sender.perform(post("/transfers/{id}", sender.id), body).andExpect(status().isCreated());

        assertBalances(9_000, 11_000);
        assertEquals(10_000L, users.reload(stranger).getBalance());
    }

    @Test
    void rejectsSelfTransferAndUnknownReceiver() throws Exception {
        send(sender, sender, "10", "PLN").andExpect(status().isBadRequest());
        sender.perform(post("/transfers/{id}", sender.id), body(999_999L, "10", "PLN")).andExpect(status().isNotFound());
        assertNothingHappened();
    }

    @Test
    void rejectsInactiveAccounts() throws Exception {
        setStatus(receiver, KeyStatus.Inactive);
        send(sender, receiver, "10", "PLN").andExpect(status().isBadRequest())
                .andExpect(content().string("Receiver is inactive."));
        setStatus(receiver, KeyStatus.Active);
        setStatus(sender, KeyStatus.Inactive);
        send(sender, receiver, "10", "PLN").andExpect(status().isUnauthorized());
        assertNothingHappened();
    }

    @ParameterizedTest
    @CsvSource({"PLN, EUR, PLN", "PLN, EUR, EUR", "PLN, PLN, EUR", "EUR, EUR, PLN", "PLN, PLN, pln", "PLN, PLN, ABC"})
    void rejectsDifferentCurrencies(String from, String to, String transferCurrency) throws Exception {
        TestUser a = users.create(AccountRole.Technican, from, 10_000);
        TestUser b = users.create(AccountRole.Technican, to, 10_000);

        send(a, b, "10", transferCurrency).andExpect(status().isBadRequest());

        assertEquals(10_000L, users.reload(a).getBalance());
        assertEquals(10_000L, users.reload(b).getBalance());
    }

    @ParameterizedTest
    @CsvSource({"EUR, 10.55, 1055, 10.555", "JPY, 500, 500, 10.5", "KWD, 1.234, 1234, 1.2345"})
    void respectsPrecisionOfCurrency(String currency, String valid, long minor, String invalid) throws Exception {
        TestUser a = users.create(AccountRole.Technican, currency, 10_000);
        TestUser b = users.create(AccountRole.Technican, currency, 0);

        send(a, b, invalid, currency).andExpect(status().isBadRequest());
        send(a, b, valid, currency).andExpect(status().isCreated());

        assertEquals(10_000 - minor, users.reload(a).getBalance());
        assertEquals(minor, users.reload(b).getBalance());
    }

    @Test
    void senderChangesOnlyTitle() throws Exception {
        long id = createTransfer();

        sender.perform(put("/transfers/{id}", id), Map.of("title", "New title"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.title").value("New title"))
                .andExpect(jsonPath("$.amount").value(10.00));

        assertBalances(9_000, 11_000);
    }

    @ParameterizedTest
    @CsvSource({"amount, 1", "currency, EUR", "toAccountId, 1", "fromAccountId, 1", "fromAccount, 1", "toAccount, 1",
            "id, 1", "localDate, 2020-01-01", "Amount, 1", "anything, x"})
    void putWithAnyOtherFieldIsRejected(String field, String value) throws Exception {
        long id = createTransfer();

        sender.perform(put("/transfers/{id}", id), Map.of("title", "Changed", field, value)).andExpect(status().isConflict());

        Transfer transfer = transferRepository.findById(id).orElseThrow();
        assertEquals("Title", transfer.getTitle());
        assertEquals(1_000L, transfer.getAmount());
        assertEquals("PLN", transfer.getCurrency());
        assertEquals(sender.id, transfer.getFromAccount().getId());
        assertEquals(receiver.id, transfer.getToAccount().getId());
        assertBalances(9_000, 11_000);
    }

    @Test
    void onlySenderEditsTitleAndItMustBeValid() throws Exception {
        long id = createTransfer();

        for (TestUser other : new TestUser[]{receiver, stranger, admin}) {
            other.perform(put("/transfers/{id}", id), Map.of("title", "x")).andExpect(status().isForbidden());
        }
        sender.perform(put("/transfers/{id}", id), Map.of("title", " ")).andExpect(status().isBadRequest());
        sender.perform(put("/transfers/{id}", id), Map.of("title", "x".repeat(256))).andExpect(status().isBadRequest());
    }

    @Test
    void nobodyDeletesTransfers() throws Exception {
        long id = createTransfer();

        for (TestUser user : new TestUser[]{sender, receiver, stranger, admin}) {
            user.perform(delete("/transfers/{id}", id)).andExpect(status().isMethodNotAllowed());
        }
        assertTrue(transferRepository.existsById(id));
    }

    @Test
    void historyAndStatisticsCoverOnlyOwnTransfers() throws Exception {
        long id = createTransfer();

        for (TestUser party : new TestUser[]{sender, receiver}) {
            party.perform(get("/transfers/{id}", id)).andExpect(status().isOk());
            party.perform(get("/transfers")).andExpect(jsonPath("$", hasSize(1)));
            party.perform(get("/transfers?currencyName=EUR")).andExpect(jsonPath("$", hasSize(0)));
            party.perform(get("/transfers/statistics")).andExpect(content().string("10.00"));
            party.perform(get("/transfers/statistics/PLN")).andExpect(content().string("10.00"));
            party.perform(get("/transfers/currency")).andExpect(jsonPath("$", contains("PLN")));
        }
        stranger.perform(get("/transfers/{id}", id)).andExpect(status().isForbidden());
        stranger.perform(get("/transfers")).andExpect(jsonPath("$", hasSize(0)));
        stranger.perform(get("/transfers?currencyName=PLN")).andExpect(jsonPath("$", hasSize(0)));
        stranger.perform(get("/transfers/statistics")).andExpect(content().string("0"));
        stranger.perform(get("/transfers/statistics/PLN")).andExpect(content().string("0"));
        stranger.perform(get("/transfers/currency")).andExpect(jsonPath("$", hasSize(0)));
        admin.perform(get("/transfers/{id}", id)).andExpect(status().isOk());
        admin.perform(get("/transfers/{id}", 999_999)).andExpect(status().isNotFound());
    }

    private ResultActions send(TestUser from, TestUser to, String amount, String currency) throws Exception {
        return from.perform(post("/transfers/{id}", from.id), body(to.id, amount, currency));
    }

    private static Map<String, Object> body(Long receiverId, String amount, String currency) {
        return new HashMap<>(Map.of("title", "Title", "amount", new BigDecimal(amount), "currency", currency,
                "toAccountId", receiverId));
    }

    private long createTransfer() throws Exception {
        send(sender, receiver, "10", "PLN").andExpect(status().isCreated());
        return transferRepository.findAllByParty(sender.id).get(0).getId();
    }

    private void setStatus(TestUser user, KeyStatus keyStatus) {
        transaction.executeWithoutResult(s -> accountRepository.updateKeyStatus(user.id, keyStatus));
    }

    private void assertBalances(long senderBalance, long receiverBalance) {
        assertEquals(senderBalance, users.reload(sender).getBalance());
        assertEquals(receiverBalance, users.reload(receiver).getBalance());
    }

    private void assertNothingHappened() {
        assertBalances(10_000, 10_000);
        assertTrue(transferRepository.findAllByParty(sender.id).isEmpty());
        assertTrue(operationRepository.findAllByAccountIdOrderById(sender.id).isEmpty());
    }

    private static void assertOperation(BalanceOperation operation, BalanceOperationType type, long amount,
                                        long balanceAfter, Long transferId, Long performedBy) {
        assertEquals(type, operation.getType());
        assertEquals(amount, operation.getAmount());
        assertEquals(balanceAfter, operation.getBalanceAfter());
        assertEquals(transferId, operation.getTransferId());
        assertEquals(performedBy, operation.getPerformedByAccountId());
    }
}
