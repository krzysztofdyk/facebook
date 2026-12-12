package facebook.jwt;

import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.account.Account;
import facebook.account.AccountDto;
import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Runs with web DEBUG logging, where Spring prints request and response objects with toString(). */
@H2IntegrationTest
@TestPropertySource(properties = "logging.level.web=debug")
@ExtendWith(OutputCaptureExtension.class)
class SensitiveDataTest {

    private static final String LOGIN = "sensitive-user";
    private static final String PASSWORD = "Very-Secret-Password";
    private static final String WRONG_PASSWORD = "Mistyped-Secret-Password";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AccountRepository accountRepository;

    @Test
    void passwordsAndTokensStayOutOfResponsesAndLogs(CapturedOutput output) throws Exception {
        String registration = post("/api/accounts", Map.of("firstName", "Test", "lastName", "User",
                "email", LOGIN + "@example.com", "city", "Krakow", "login", LOGIN, "password", PASSWORD));
        String failedLogin = post("/authenticate", Map.of("login", LOGIN, "password", WRONG_PASSWORD));
        String login = post("/authenticate", Map.of("login", LOGIN, "password", PASSWORD));
        String token = objectMapper.readTree(login).get("jwtTokenJava").asText();
        String account = authorizedGet("/api/accounts/" + LOGIN, token);
        assertTrue(promote(LOGIN));
        String accounts = authorizedGet("/api/accounts?isActive=true", token);
        authorizedGet("/api/houses", token + "x");
        String hash = accountRepository.findByLogin(LOGIN).orElseThrow().getPassword();

        assertTrue(account.contains(LOGIN + "@example.com"));
        assertTrue(accounts.contains(LOGIN + "@example.com"));
        for (String response : new String[]{registration, failedLogin, login, account, accounts}) {
            assertFalse(response.contains("password"), "password field in response");
            assertNoSecrets(response, PASSWORD, WRONG_PASSWORD, hash);
        }
        assertTrue(output.getAll().contains("AccountDto("), "request logging is not active");
        assertNoSecrets(output.getAll(), PASSWORD, WRONG_PASSWORD, hash, token);
    }

    @Test
    void accountTypesNeverExposePassword() throws Exception {
        Account account = new Account();
        account.setPassword(PASSWORD);
        AccountDto dto = objectMapper.readValue("{\"firstName\":\"A\",\"lastName\":\"B\",\"password\":\"" + PASSWORD + "\"}", AccountDto.class);

        assertTrue(PASSWORD.equals(dto.getPassword()), "password must still be accepted on input");
        for (Object value : new Object[]{account, dto}) {
            assertFalse(objectMapper.writeValueAsString(value).contains("password"));
            assertNoSecrets(value.toString(), PASSWORD);
        }
    }

    private boolean promote(String login) {
        Account account = accountRepository.findByLogin(login).orElseThrow();
        account.setAccountRole(AccountRole.Admin);
        return accountRepository.save(account).getAccountRole() == AccountRole.Admin;
    }

    private static void assertNoSecrets(String text, String... secrets) {
        for (int i = 0; i < secrets.length; i++) {
            assertFalse(text.contains(secrets[i]), "secret #" + i + " leaked");
        }
    }

    private String post(String path, Map<String, String> body) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.post(path)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andReturn().getResponse().getContentAsString();
    }

    private String authorizedGet(String path, String token) throws Exception {
        return mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
    }
}
