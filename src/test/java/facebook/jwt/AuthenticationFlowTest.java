package facebook.jwt;

import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.support.H2IntegrationTest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Date;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class AuthenticationFlowTest {

    private static final String PASSWORD = "correct-password";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Value("${jwt.secret}")
    private String jwtSecret;

    @Test
    void registeredUserLogsInAndReachesProtectedEndpoint() throws Exception {
        register("flow-user");

        mockMvc.perform(get("/api/accounts/flow-user").header("Authorization", "Bearer " + token("flow-user")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Test"));
    }

    @Test
    void wrongPasswordReturns401() throws Exception {
        register("wrong-password-user");

        login("wrong-password-user", "incorrect").andExpect(status().isUnauthorized());
    }

    @Test
    void unknownUserReturns401() throws Exception {
        login("nobody", PASSWORD).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/houses", "/api/accounts/anyone", "/api/transfers", "/api/reservations", "/api/images", "/api/xml"})
    void missingTokenReturns401(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer abc", "Bearer a.b.c", "Bearer ", "Basic amFuOnBhc3N3b3JkMTIzNA=="})
    void invalidTokenReturns401(String header) throws Exception {
        mockMvc.perform(get("/api/houses").header("Authorization", header)).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenWithTamperedSignatureReturns401() throws Exception {
        register("tampered-user");
        String token = token("tampered-user");
        String unsigned = token.substring(0, token.lastIndexOf('.') + 1);

        mockMvc.perform(get("/api/houses").header("Authorization", "Bearer " + unsigned + "AAAA"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenReturns401() throws Exception {
        register("expired-user");

        mockMvc.perform(get("/api/houses")
                        .header("Authorization", "Bearer " + sign("expired-user", new Date(System.currentTimeMillis() - 1000))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenOfNonExistingUserReturns401() throws Exception {
        mockMvc.perform(get("/api/houses")
                        .header("Authorization", "Bearer " + sign("ghost", new Date(System.currentTimeMillis() + 60_000))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginIgnoresStaleToken() throws Exception {
        register("stale-user");

        mockMvc.perform(post("/authenticate").header("Authorization", "Bearer stale")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("login", "stale-user", "password", PASSWORD))))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/accounts", "/accounts/1", "/houses", "/auths", "/profile"})
    void springDataRestEndpointsAreGone(String path) throws Exception {
        String login = "rest" + path.replace('/', '-');
        register(login);

        mockMvc.perform(get(path).header("Authorization", "Bearer " + token(login))).andExpect(status().isNotFound());
    }

    private void register(String login) throws Exception {
        mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Test", "lastName", "User", "email", login + "@example.com",
                                "city", "Krakow", "login", login, "password", PASSWORD))))
                .andExpect(status().isOk());
    }

    private ResultActions login(String login, String password) throws Exception {
        return mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("login", login, "password", password))));
    }

    private String token(String login) throws Exception {
        String body = login(login, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("jwtTokenJava").asText();
    }

    private String sign(String login, Date expiration) {
        return Jwts.builder().setSubject(login).setExpiration(expiration)
                .signWith(SignatureAlgorithm.HS512, jwtSecret).compact();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
