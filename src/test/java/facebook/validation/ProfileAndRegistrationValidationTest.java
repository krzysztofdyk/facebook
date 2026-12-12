package facebook.validation;

import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.account.Account;
import facebook.account.AccountDto;
import facebook.account.AccountRepository;
import facebook.account.AccountService;
import facebook.enums.AccountRole;
import facebook.enums.AccountStatus;
import facebook.enums.KeyStatus;
import facebook.exeptions.InvalidFieldsException;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class ProfileAndRegistrationValidationTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private AccountService accountService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    private TestUser user;
    private String newLogin;

    @BeforeEach
    void createUser() throws Exception {
        user = users.create(AccountRole.Technican);
    }

    @Test
    void missingOrNullEmailAndCityStayAsTheyWere() throws Exception {
        String email = users.reload(user).getEmail();

        edit("{\"firstName\":\"New\",\"lastName\":\"Name\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("New"))
                .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.city").value("Krakow"));
        edit("{\"firstName\":\"New\",\"lastName\":\"Name\",\"email\":null,\"city\":null}").andExpect(status().isOk());

        assertEquals(email, users.reload(user).getEmail());
        assertEquals("Krakow", users.reload(user).getCity());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void emptyCityClearsOnlyTheCity(String city) throws Exception {
        String email = users.reload(user).getEmail();

        edit("{\"firstName\":\"A\",\"lastName\":\"B\",\"city\":\"" + city + "\"}").andExpect(status().isOk());

        assertNull(users.reload(user).getCity());
        assertEquals(email, users.reload(user).getEmail());
    }

    @Test
    void emptyEmailIsRejectedAndNothingIsSaved() throws Exception {
        String email = users.reload(user).getEmail();

        edit("{\"firstName\":\"Changed\",\"lastName\":\"B\",\"email\":\"\",\"city\":\"Gdynia\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("Email is not valid."));

        Account saved = users.reload(user);
        assertEquals("Test", saved.getFirstName());
        assertEquals(email, saved.getEmail());
        assertEquals("Krakow", saved.getCity());
    }

    @Test
    void profileCannotChangeBalanceRoleLoginCurrencyOrStatus() throws Exception {
        Account before = users.reload(user);

        edit("{\"firstName\":\"A\",\"lastName\":\"B\",\"balance\":999999,\"accountRole\":\"Admin\",\"login\":\"other\","
                + "\"currency\":\"EUR\",\"keyStatus\":\"Inactive\",\"accountStatus\":\"Employee\",\"id\":1,"
                + "\"password\":\"another-password\"}").andExpect(status().isOk());

        Account after = users.reload(user);
        assertEquals(before.getBalance(), after.getBalance());
        assertEquals(before.getAccountRole(), after.getAccountRole());
        assertEquals(before.getLogin(), after.getLogin());
        assertEquals(before.getCurrency(), after.getCurrency());
        assertEquals(before.getKeyStatus(), after.getKeyStatus());
        assertEquals(before.getAccountStatus(), after.getAccountStatus());
        assertEquals(before.getPassword(), after.getPassword());
    }

    @Test
    void registrationReportsAllWrongFieldsAtOnce() throws Exception {
        register(Map.of("login", "x", "password", "short", "firstName", "", "lastName", " ", "email", "wrong",
                "city", "c".repeat(256), "currency", "XXXX")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.errors.login").value("Login is not allowed."))
                .andExpect(jsonPath("$.errors.password").value("Password must have at least 8 characters."))
                .andExpect(jsonPath("$.errors.firstName").value("First name is required."))
                .andExpect(jsonPath("$.errors.lastName").value("Last name is required."))
                .andExpect(jsonPath("$.errors.email").value("Email is not valid."))
                .andExpect(jsonPath("$.errors.city").value("City is too long."))
                .andExpect(jsonPath("$.errors.currency").value("Currency must be a valid ISO 4217 code."));
    }

    @Test
    void missingNullTooLongAndForbiddenTextsGiveBadRequest() throws Exception {
        registerWith("firstName", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").value("First name is required."));
        registerWith("lastName", "x".repeat(256)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.lastName").value("Last name is too long."));
        registerWith("city", "a\0b").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.city").value("City contains a forbidden character."));
        registerWith("email", "a@b\0c").andExpect(status().isBadRequest());
        registerWith("firstName", "x".repeat(255)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"1234567, 400", "12345678, 200", "zażółćg, 400", "zażółćgę, 200"})
    void newPasswordNeedsEightCharacters(String password, int expected) throws Exception {
        registerWith("password", password).andExpect(status().is(expected));

        if (expected == 200) {
            String stored = accountRepository.findByLogin(newLogin).orElseThrow().getPassword();
            assertTrue(stored.startsWith("$2") && passwordEncoder.matches(password, stored));
        }
    }

    @Test
    void existingShortPasswordStillWorks() throws Exception {
        accountRepository.save(Account.builder().login("old-short").password(passwordEncoder.encode("abc"))
                .email("old-short@example.com").firstName("A").lastName("B").keyStatus(KeyStatus.Active)
                .accountStatus(AccountStatus.Candidate).accountRole(AccountRole.Technican).available(true)
                .balance(0L).currency("PLN").build());

        mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"login\":\"old-short\",\"password\":\"abc\"}")).andExpect(status().isOk());
    }

    @Test
    void servicesAreProtectedWithoutControllers() {
        AccountDto empty = AccountDto.builder().build();

        InvalidFieldsException registration = assertThrows(InvalidFieldsException.class, () -> accountService.createAccount(empty));
        assertEquals(Set.of("login", "password", "firstName", "lastName", "email"), registration.getErrors().keySet());
        InvalidFieldsException edit = assertThrows(InvalidFieldsException.class, () -> accountService.updateAccount(user.id, empty));
        assertEquals(Set.of("firstName", "lastName"), edit.getErrors().keySet());
    }

    @Test
    void inactiveFilterReturnsOnlyInactiveAccounts() throws Exception {
        TestUser admin = users.create(AccountRole.Admin);
        admin.perform(delete("/api/accounts/{id}", user.id)).andExpect(status().isOk());

        admin.perform(get("/api/accounts?isActive=false")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(user.id.intValue())))
                .andExpect(jsonPath("$[*].id", not(hasItem(admin.id.intValue()))))
                .andExpect(jsonPath("$[?(@.keyStatus == 'Active')]").isEmpty());
    }

    /** Registration is tested with one changed field, always under a new login. */
    private ResultActions registerWith(String field, String value) throws Exception {
        newLogin = "valid-" + UUID.randomUUID();
        Map<String, String> body = new HashMap<>(Map.of("login", newLogin, "password", "valid-pass-1",
                "firstName", "A", "lastName", "B", "email", newLogin + "@example.com"));
        body.put(field, value);
        return register(body);
    }

    private ResultActions register(Map<String, String> body) throws Exception {
        return mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions edit(String json) throws Exception {
        return user.perform(put("/api/accounts/{id}", user.id).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
