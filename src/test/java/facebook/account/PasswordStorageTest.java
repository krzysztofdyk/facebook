package facebook.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.support.H2IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class PasswordStorageTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void storesSaltedBcryptHash() throws Exception {
        register("hash-one", "same-password").andExpect(status().isOk());
        register("hash-two", "same-password").andExpect(status().isOk());

        String first = storedPassword("hash-one");
        assertTrue(first.matches("\\$2[aby]\\$\\d{2}\\$.{53}"), "not a BCrypt hash");
        assertTrue(passwordEncoder.matches("same-password", first));
        assertNotEquals(first, storedPassword("hash-two"));
    }

    @Test
    void storedHashCannotBeUsedAsPassword() throws Exception {
        register("hash-login", "real-password").andExpect(status().isOk());

        mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("login", "hash-login", "password", storedPassword("hash-login")))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingBlankAndTooLongPassword() throws Exception {
        register("no-password", null).andExpect(status().isBadRequest());
        register("blank-password", "  ").andExpect(status().isBadRequest());
        register("long-password", "x".repeat(73)).andExpect(status().isBadRequest());
        assertTrue(accountRepository.findByLogin("no-password").isEmpty());
    }

    private String storedPassword(String login) {
        return accountRepository.findByLogin(login).orElseThrow().getPassword();
    }

    private ResultActions register(String login, String password) throws Exception {
        Map<String, String> body = new HashMap<>(Map.of("firstName", "Test", "lastName", "User",
                "email", login + "@example.com", "city", "Krakow", "login", login));
        body.put("password", password);
        return mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }
}
