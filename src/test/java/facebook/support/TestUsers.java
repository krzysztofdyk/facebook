package facebook.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.enums.AccountStatus;
import facebook.enums.KeyStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;
import java.util.UUID;

/** Creates accounts with unique logins and sends requests with their real JWT. */
@Component
@RequiredArgsConstructor
public class TestUsers {

    public static final String PASSWORD = "test-password";

    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;

    public TestUser create(AccountRole role) throws Exception {
        return create(role, "PLN", 10_000L);
    }

    /** Balance in minor units, for example 10_000 = 100.00 PLN. */
    public TestUser create(AccountRole role, String currency, long balance) throws Exception {
        String login = role + "-" + UUID.randomUUID();
        Account account = accountRepository.save(Account.builder()
                .login(login).password(passwordEncoder.encode(PASSWORD)).email(login + "@example.com")
                .firstName("Test").lastName("User").city("Krakow")
                .keyStatus(KeyStatus.Active).accountStatus(AccountStatus.Candidate).accountRole(role)
                .available(true).balance(balance).currency(currency).build());
        String body = mockMvc.perform(MockMvcRequestBuilders.post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("login", login, "password", PASSWORD))))
                .andReturn().getResponse().getContentAsString();
        return new TestUser(account.getId(), login, objectMapper.readTree(body).get("jwtTokenJava").asText());
    }

    public Account reload(TestUser user) {
        return accountRepository.findById(user.id).orElseThrow();
    }

    /** POST that creates a transfer, with a new idempotency key. */
    public static MockHttpServletRequestBuilder transferFrom(TestUser sender) {
        return MockMvcRequestBuilders.post("/api/transfers/{id}", sender.id).header("Idempotency-Key", UUID.randomUUID());
    }

    public class TestUser {
        public final Long id;
        public final String login;
        public final String token;

        private TestUser(Long id, String login, String token) {
            this.id = id;
            this.login = login;
            this.token = token;
        }

        public ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
            return mockMvc.perform(request.header("Authorization", "Bearer " + token));
        }

        public ResultActions perform(MockHttpServletRequestBuilder request, Object body) throws Exception {
            return perform(request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)));
        }
    }
}
