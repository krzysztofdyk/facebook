package facebook.access;

import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class AccountAccessTest {

    private static final String ADMIN_API = "/api/accounts/admin/{id}/";
    private static final Map<String, String> PROFILE =
            Map.of("firstName", "New", "lastName", "Name", "email", "new@example.com", "city", "Gdynia");

    @Autowired
    private TestUsers users;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private MockMvc mockMvc;

    private TestUser user;
    private TestUser other;
    private TestUser admin;

    @BeforeEach
    void createUsers() throws Exception {
        user = users.create(AccountRole.Technican);
        other = users.create(AccountRole.Technican);
        admin = users.create(AccountRole.Admin);
    }

    @ParameterizedTest
    @EnumSource(value = AccountRole.class, names = {"Technican", "HR"})
    void regularRolesCannotUseAdminEndpoints(AccountRole role) throws Exception {
        TestUser regular = users.create(role);

        for (TestUser target : new TestUser[]{regular, other}) {
            regular.perform(put(ADMIN_API + "role", target.id), "Admin").andExpect(status().isForbidden());
            regular.perform(put(ADMIN_API + "status", target.id)).andExpect(status().isForbidden());
            regular.perform(put(ADMIN_API + "balance", target.id), Map.of("money", 500)).andExpect(status().isForbidden());
        }

        assertEquals(role, users.reload(regular).getAccountRole());
        assertEquals(AccountRole.Technican, users.reload(other).getAccountRole());
        assertEquals(10_000L, users.reload(regular).getBalance());
    }

    @Test
    void anonymousCannotUseAdminEndpoints() throws Exception {
        mockMvc.perform(put(ADMIN_API + "status", user.id)).andExpect(status().isUnauthorized());
    }

    @Test
    void registrationIgnoresPrivilegedFields() throws Exception {
        mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"sneaky@example.com\",\"login\":\"sneaky\","
                                + "\"password\":\"test-password\",\"accountRole\":\"Admin\",\"balance\":999999,\"id\":" + user.id + "}"))
                .andExpect(status().isOk());

        Account account = accountRepository.findByLogin("sneaky").orElseThrow();
        assertEquals(AccountRole.Technican, account.getAccountRole());
        assertEquals(0L, account.getBalance());
    }

    @Test
    void meReturnsAccountFromToken() throws Exception {
        user.perform(get("/api/accounts/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.id))
                .andExpect(jsonPath("$.password").doesNotExist());
        mockMvc.perform(get("/api/accounts/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void userReadsOnlyOwnAccount() throws Exception {
        user.perform(get("/api/accounts/{login}", user.login)).andExpect(status().isOk());
        user.perform(get("/api/accounts/{login}", other.login)).andExpect(status().isForbidden());
        user.perform(get("/api/accounts/no-such-login")).andExpect(status().isForbidden());
        user.perform(get("/api/accounts?isActive=true")).andExpect(status().isForbidden());
    }

    @Test
    void userEditsOnlyOwnProfileAndNothingElse() throws Exception {
        user.perform(put("/api/accounts/{id}", other.id), PROFILE).andExpect(status().isForbidden());
        user.perform(delete("/api/accounts/{id}", other.id)).andExpect(status().isForbidden());
        assertEquals("Krakow", users.reload(other).getCity());

        String hash = users.reload(user).getPassword();
        user.perform(put("/api/accounts/{id}", user.id), Map.of("firstName", "New", "lastName", "Name",
                        "email", "new@example.com", "city", "Gdynia", "balance", 999999, "accountRole", "Admin",
                        "login", other.login, "password", "changed-password"))
                .andExpect(status().isOk());

        Account account = users.reload(user);
        assertEquals("Gdynia", account.getCity());
        assertEquals(10_000L, account.getBalance());
        assertEquals(AccountRole.Technican, account.getAccountRole());
        assertEquals(user.login, account.getLogin());
        assertEquals(hash, account.getPassword());
    }

    @Test
    void profileUpdateRequiresNames() throws Exception {
        user.perform(put("/api/accounts/{id}", user.id), Map.of("city", "Gdynia")).andExpect(status().isBadRequest());
    }

    @Test
    void adminManagesAccounts() throws Exception {
        admin.perform(get("/api/accounts?isActive=true")).andExpect(status().isOk());
        admin.perform(get("/api/accounts/{login}", user.login)).andExpect(status().isOk());
        admin.perform(get("/api/accounts/no-such-login")).andExpect(status().isNotFound());
        admin.perform(put("/api/accounts/{id}", user.id), Map.of("firstName", "By", "lastName", "Admin")).andExpect(status().isOk());
        admin.perform(put(ADMIN_API + "balance", user.id), Map.of("money", -100)).andExpect(status().isOk());
        assertEquals(0L, users.reload(user).getBalance());
        admin.perform(put(ADMIN_API + "balance", user.id), Map.of("money", -1)).andExpect(status().isConflict());
        admin.perform(put(ADMIN_API + "balance", user.id), Map.of()).andExpect(status().isBadRequest());
        admin.perform(put(ADMIN_API + "role", 999_999), "HR").andExpect(status().isNotFound());
        admin.perform(put(ADMIN_API + "status", 999_999)).andExpect(status().isNotFound());
        admin.perform(put(ADMIN_API + "balance", 999_999), Map.of("money", 1)).andExpect(status().isNotFound());
    }

    @Test
    void roleChangeWorksForTokensIssuedEarlier() throws Exception {
        admin.perform(put(ADMIN_API + "role", user.id), "Admin").andExpect(status().isOk());
        user.perform(get("/api/accounts?isActive=true")).andExpect(status().isOk());

        admin.perform(put(ADMIN_API + "role", user.id), "HR").andExpect(status().isOk());
        user.perform(get("/api/accounts?isActive=true")).andExpect(status().isForbidden());
    }

    @Test
    void adminCannotLockThemselvesOut() throws Exception {
        admin.perform(put(ADMIN_API + "role", admin.id), "HR").andExpect(status().isConflict());
        admin.perform(put(ADMIN_API + "status", admin.id)).andExpect(status().isConflict());
        assertEquals(AccountRole.Admin, users.reload(admin).getAccountRole());
    }
}
