package facebook.transfer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class TransferIdempotencyTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private TransferRepository transferRepository;
    @Autowired
    private TransferIdempotencyRepository idempotencyRepository;
    @Autowired
    private ObjectMapper objectMapper;

    private TestUser sender;
    private TestUser receiver;
    private TestUser other;
    private String key;

    @BeforeEach
    void createUsers() throws Exception {
        sender = users.create(AccountRole.Technican);
        receiver = users.create(AccountRole.Technican);
        other = users.create(AccountRole.Technican);
        key = UUID.randomUUID().toString();
    }

    @Test
    void repeatedRequestReturnsFirstTransferAndMovesMoneyOnce() throws Exception {
        JsonNode first = json(send(sender, key, body()).andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false")));
        JsonNode second = json(send(sender, key, body()).andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true")));

        assertEquals(first.get("id"), second.get("id"));
        assertEquals(first.get("amount"), second.get("amount"));
        assertTransferredOnce();
    }

    @Test
    void repeatedRequestWorksEvenWhenMoneyIsGoneOrReceiverInactive() throws Exception {
        Map<String, Object> all = body();
        all.put("amount", 100);
        send(sender, key, all).andExpect(status().isCreated());
        TestUser admin = users.create(AccountRole.Admin);
        admin.perform(put("/api/accounts/admin/{id}/status", receiver.id)).andExpect(status().isOk());

        send(sender, key, all).andExpect(status().isCreated()).andExpect(header().string("Idempotent-Replayed", "true"));
        assertEquals(0L, users.reload(sender).getBalance());
    }

    @Test
    void keyCannotBeReusedForAnotherTransfer() throws Exception {
        send(sender, key, body()).andExpect(status().isCreated());

        for (Map.Entry<String, Object> change : Map.<String, Object>of("amount", 11, "toAccountId", other.id,
                "title", "Other").entrySet()) {
            Map<String, Object> changed = body();
            changed.put(change.getKey(), change.getValue());
            send(sender, key, changed).andExpect(status().isConflict());
        }
        assertTransferredOnce();
        assertEquals(10_000L, users.reload(other).getBalance());
    }

    @Test
    void sameAmountWrittenDifferentlyIsTheSameRequest() throws Exception {
        send(sender, key, body()).andExpect(status().isCreated());
        Map<String, Object> same = body();
        same.put("amount", "10.00");

        send(sender, key, same).andExpect(status().isCreated()).andExpect(header().string("Idempotent-Replayed", "true"));
        assertTransferredOnce();
    }

    @Test
    void titleChangedLaterDoesNotBreakRepeating() throws Exception {
        long id = json(send(sender, key, body())).get("id").asLong();
        sender.perform(put("/api/transfers/{id}", id), Map.of("title", "Renamed")).andExpect(status().isAccepted());

        send(sender, key, body()).andExpect(status().isCreated()).andExpect(header().string("Idempotent-Replayed", "true"));
        assertTransferredOnce();
    }

    @Test
    void parallelRequestsWithOneKeyMoveMoneyOnce() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            futures.add(executor.submit(() -> {
                start.await();
                return send(sender, key, body()).andReturn().getResponse();
            }));
        }
        start.countDown();
        Set<String> ids = new HashSet<>();
        int created = 0;
        for (Future<MockHttpServletResponse> future : futures) {
            MockHttpServletResponse response = future.get();
            assertEquals(201, response.getStatus());
            ids.add(objectMapper.readTree(response.getContentAsString()).get("id").asText());
            created += "false".equals(response.getHeader("Idempotent-Replayed")) ? 1 : 0;
        }
        executor.shutdown();

        assertEquals(1, ids.size());
        assertEquals(1, created);
        assertTransferredOnce();
    }

    @Test
    void oldAddressWorksAndSharesTheKey() throws Exception {
        send(sender, key, body()).andExpect(status().isCreated());

        sender.perform(post("/transfers/{id}", sender.id).header("Idempotency-Key", key), body())
                .andExpect(status().isCreated()).andExpect(header().string("Idempotent-Replayed", "true"));
        sender.perform(get("/transfers")).andExpect(status().isOk());
        assertTransferredOnce();
    }

    @Test
    void differentUsersMayUseTheSameKey() throws Exception {
        send(sender, key, body()).andExpect(status().isCreated());

        send(other, key, body()).andExpect(status().isCreated()).andExpect(header().string("Idempotent-Replayed", "false"));
    }

    @Test
    void failedTransferDoesNotUseUpTheKey() throws Exception {
        Map<String, Object> tooMuch = body();
        tooMuch.put("amount", 1000);
        send(sender, key, tooMuch).andExpect(status().isConflict());

        send(sender, key, body()).andExpect(status().isCreated()).andExpect(header().string("Idempotent-Replayed", "false"));
    }

    @Test
    void keyIsRequiredAndValidated() throws Exception {
        sender.perform(post("/api/transfers/{id}", sender.id), body()).andExpect(status().isBadRequest());
        for (String invalid : new String[]{"", "short", "with space in it", "x".repeat(101)}) {
            send(sender, invalid, body()).andExpect(status().isBadRequest());
        }
        assertEquals(10_000L, users.reload(sender).getBalance());
    }

    @Test
    void databaseRefusesDuplicateKey() {
        idempotencyRepository.save(record());

        assertThrows(DataIntegrityViolationException.class, () -> idempotencyRepository.save(record()));
    }

    private TransferIdempotency record() {
        return TransferIdempotency.builder().accountId(sender.id).idempotencyKey(key).requestHash("h")
                .transferId(1L).createdAt(Instant.now()).build();
    }

    private ResultActions send(TestUser from, String idempotencyKey, Map<String, Object> body) throws Exception {
        return from.perform(post("/api/transfers/{id}", from.id).header("Idempotency-Key", idempotencyKey), body);
    }

    private Map<String, Object> body() {
        return new HashMap<>(Map.of("title", "Rent", "amount", 10, "currency", "PLN", "toAccountId", receiver.id));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private void assertTransferredOnce() {
        assertEquals(9_000L, users.reload(sender).getBalance());
        assertEquals(11_000L, users.reload(receiver).getBalance());
        assertEquals(1, transferRepository.findAllByParty(sender.id).size());
    }
}
