package facebook.balance;

import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Real parallel requests. H2 locks rows similarly to PostgreSQL, but not identically. */
@H2IntegrationTest
class ConcurrentBalanceTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private BalanceOperationRepository operationRepository;

    @Test
    void parallelTransfersCannotSpendMoreThanBalance() throws Exception {
        TestUser sender = users.create(AccountRole.Technican);
        TestUser receiver = users.create(AccountRole.Technican);

        List<Integer> statuses = runTogether(Collections.nCopies(8, () -> transfer(sender, receiver, 30)));

        assertEquals(3, Collections.frequency(statuses, 201));
        assertEquals(5, Collections.frequency(statuses, 409));
        assertBalance(sender, 1_000);
        assertBalance(receiver, 19_000);
    }

    @Test
    void oppositeTransfersDoNotDeadlockOrLoseMoney() throws Exception {
        TestUser a = users.create(AccountRole.Technican);
        TestUser b = users.create(AccountRole.Technican);
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            calls.add(() -> transfer(a, b, 10));
            calls.add(() -> transfer(b, a, 5));
        }

        assertEquals(Collections.nCopies(12, 201), runTogether(calls));

        assertBalance(a, 7_000);
        assertBalance(b, 13_000);
    }

    @Test
    void adminAdjustmentsTransfersAndProfileEditsDoNotOverwriteEachOther() throws Exception {
        TestUser a = users.create(AccountRole.Technican);
        TestUser b = users.create(AccountRole.Technican);
        TestUser admin = users.create(AccountRole.Admin);
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            calls.add(() -> transfer(a, b, 10));
            calls.add(() -> adjust(admin, a, 7));
            calls.add(() -> adjust(admin, b, -3));
            calls.add(() -> a.perform(put("/api/accounts/{id}", a.id), Map.of("firstName", "N", "lastName", "N"))
                    .andReturn().getResponse().getStatus());
        }

        runTogether(calls).forEach(status -> assertEquals(2, status / 100));

        assertBalance(a, 8_800);
        assertBalance(b, 12_800);
    }

    /** Compares the balance with the sum of recorded operations as well. */
    private void assertBalance(TestUser user, long expected) {
        List<BalanceOperation> operations = operationRepository.findAllByAccountIdOrderById(user.id);
        assertEquals(expected, users.reload(user).getBalance());
        assertEquals(expected, 10_000 + operations.stream().mapToLong(BalanceOperation::getAmount).sum());
        assertEquals(expected, operations.get(operations.size() - 1).getBalanceAfter());
    }

    private static int transfer(TestUser from, TestUser to, int amount) throws Exception {
        return from.perform(post("/transfers/{id}", from.id),
                        Map.of("title", "t", "amount", amount, "currency", "PLN", "toAccountId", to.id))
                .andReturn().getResponse().getStatus();
    }

    private static int adjust(TestUser admin, TestUser target, int money) throws Exception {
        return admin.perform(put("/api/accounts/admin/{id}/balance", target.id), Map.of("money", money))
                .andReturn().getResponse().getStatus();
    }

    private static List<Integer> runTogether(List<Callable<Integer>> calls) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(calls.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> call : calls) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }
}
