package facebook.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.hasItems;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class AccountLifecycleTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void takenLoginIsRejectedAndOwnerKeepsAccess() throws Exception {
        register("Owner-1", "owner1@example.com", "owner-password").andExpect(status().isOk());

        register("Owner-1", "thief1@example.com", "thief-password").andExpect(status().isConflict());
        register("owner-1", "thief2@example.com", "thief-password").andExpect(status().isConflict());

        login("Owner-1", "owner-password", "10.0.0.1").andExpect(status().isOk());
        login("Owner-1", "thief-password", "10.0.0.2").andExpect(status().isUnauthorized());
    }

    @Test
    void takenEmailIsRejectedAtRegistrationAndProfileUpdate() throws Exception {
        register("email-user", "Same@Example.com", "some-password").andExpect(status().isOk());
        register("email-user2", "same@example.com", "some-password").andExpect(status().isConflict());

        TestUser user = users.create(AccountRole.Technican);
        user.perform(put("/api/accounts/{id}", user.id), profile("SAME@example.com")).andExpect(status().isConflict());
        user.perform(put("/api/accounts/{id}", user.id), profile("not-an-email")).andExpect(status().isBadRequest());
        user.perform(put("/api/accounts/{id}", user.id), profile(users.reload(user).getEmail())).andExpect(status().isOk());
    }

    @Test
    void parallelRegistrationsOfOneLoginCreateOneAccount() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(6);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String email = "race" + i + "@example.com";
            futures.add(executor.submit(() -> {
                start.await();
                return register("race-login", email, "some-password").andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        executor.shutdown();

        assertEquals(1, Collections.frequency(statuses, 200));
        assertEquals(5, Collections.frequency(statuses, 409));
    }

    @ParameterizedTest
    @ValueSource(strings = {"me", "ME", "xlsx", "admin", "lookup", "ab", "a/b", "with space", "a\\b", "  "})
    void forbiddenLoginsAreRejected(String login) throws Exception {
        register(login, "forbidden@example.com", "some-password").andExpect(status().isBadRequest());
    }

    @Test
    void inactiveAccountCannotLogInAndItsTokensStopWorking() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        TestUser admin = users.create(AccountRole.Admin);

        admin.perform(put("/api/accounts/admin/{id}/status", user.id)).andExpect(status().isOk());

        user.perform(get("/api/accounts/me")).andExpect(status().isUnauthorized());
        login(user.login, TestUsers.PASSWORD, "10.0.0.3").andExpect(status().isUnauthorized());

        admin.perform(put("/api/accounts/admin/{id}/status", user.id)).andExpect(status().isOk());
        login(user.login, TestUsers.PASSWORD, "10.0.0.3").andExpect(status().isOk());
    }

    @Test
    void deletedAccountIsReallyDeactivated() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        TestUser admin = users.create(AccountRole.Admin);

        user.perform(delete("/api/accounts/{id}", user.id)).andExpect(status().isOk());

        assertEquals(KeyStatus.Inactive, users.reload(user).getKeyStatus());
        assertEquals(10_000L, users.reload(user).getBalance());
        user.perform(get("/api/accounts/me")).andExpect(status().isUnauthorized());
        admin.perform(delete("/api/accounts/{id}", 999_999)).andExpect(status().isNotFound());
        admin.perform(delete("/api/accounts/{id}", admin.id)).andExpect(status().isConflict());
    }

    @Test
    void accountListWorksWithAndWithoutParameter() throws Exception {
        TestUser active = users.create(AccountRole.Technican);
        TestUser inactive = users.create(AccountRole.Technican);
        TestUser admin = users.create(AccountRole.Admin);
        admin.perform(delete("/api/accounts/{id}", inactive.id)).andExpect(status().isOk());

        admin.perform(get("/api/accounts")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItems(active.id.intValue(), inactive.id.intValue())));
        admin.perform(get("/api/accounts?isActive=true")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.keyStatus == 'Inactive')]").isEmpty());
    }

    @Test
    void guessingIsBlockedForAttackerButNotForOwner() throws Exception {
        TestUser owner = users.create(AccountRole.Technican);
        for (int i = 0; i < 5; i++) {
            login(owner.login, "guess" + i, "10.6.6.6").andExpect(status().isUnauthorized());
        }

        login(owner.login, TestUsers.PASSWORD, "10.6.6.6").andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        login(owner.login, TestUsers.PASSWORD, "10.0.0.4").andExpect(status().isOk());
        owner.perform(get("/api/accounts/me")).andExpect(status().isOk());
    }

    private ResultActions register(String login, String email, String password) throws Exception {
        Map<String, String> body = new HashMap<>(profile(email));
        body.put("login", login);
        body.put("password", password);
        return mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions login(String login, String password, String address) throws Exception {
        return mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .content(objectMapper.writeValueAsString(Map.of("login", login, "password", password))));
    }

    private static Map<String, String> profile(String email) {
        return Map.of("firstName", "A", "lastName", "B", "email", email);
    }
}
