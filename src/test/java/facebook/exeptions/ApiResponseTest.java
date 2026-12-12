package facebook.exeptions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestFiles;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.servlet.RequestDispatcher;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static facebook.support.TestUsers.transferFrom;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The contract for the frontend: one shape of errors, and saved objects returned by every write. */
@H2IntegrationTest
class ApiResponseTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    private TestUser user;
    private TestUser receiver;
    private TestUser admin;

    @BeforeEach
    void createUsers() throws Exception {
        user = users.create(AccountRole.Technican);
        receiver = users.create(AccountRole.HR);
        admin = users.create(AccountRole.Admin);
    }

    @Test
    void controllerErrorsHaveOneShapeAndReadableMessage() throws Exception {
        Map<String, Object> transfer = Map.of("title", "t", "amount", 1000, "currency", "PLN", "toAccountId", receiver.id);

        expectError(register(user.login, "new@example.com"), 409, "Login is already taken.", "/api/accounts");
        expectError(register("new-login", "wrong"), 400, "Email is not valid.", "/api/accounts");
        expectError(user.perform(transferFrom(user), transfer), 409, "Insufficient balance.", "/api/transfers/" + user.id);
        expectError(admin.perform(put("/api/accounts/admin/{id}/balance", user.id), Map.of("money", "0.001")), 400,
                "Amount is too large or has more than 2 decimal places allowed for PLN.", "/api/accounts/admin/" + user.id + "/balance");
        expectError(admin.perform(get("/api/images/download/999999")), 404, "Image was not found.", "/api/images/download/999999");
        expectError(admin.perform(put("/api/houses/999999"), Map.of("name", "x")), 404, "House was not found.", "/api/houses/999999");
        expectError(admin.perform(delete("/api/houses/999999")), 404, "House was not found.", "/api/houses/999999");
        expectError(login("wrong-password"), 401, "Invalid credentials", "/authenticate");
        expectError(uploadImage("text".getBytes()), 415, "Only JPEG, PNG and GIF images are accepted.", "/api/images/upload/" + user.id);
    }

    @Test
    void errorsFoundBySpringHaveTheSameShape() throws Exception {
        String accounts = "/api/accounts/" + user.id;

        expectError(user.perform(put(accounts).contentType(MediaType.APPLICATION_JSON).content("{broken")), 400,
                "The request body is missing or has a wrong format.", accounts);
        expectError(admin.perform(put("/api/accounts/admin/{id}/role", user.id), "King"), 400,
                "The request body is missing or has a wrong format.", "/api/accounts/admin/" + user.id + "/role");
        expectError(admin.perform(get("/api/accounts?isActive=maybe")), 400, "Parameter 'isActive' has a wrong value.", "/api/accounts");
        expectError(user.perform(delete("/api/transfers/1")), 405, "Request method 'DELETE' not supported", "/api/transfers/1");
        expectError(user.perform(multipart("/api/images/upload/{id}", user.id)), 400,
                "Required request part 'image' is not present", "/api/images/upload/" + user.id);
        expectError(user.perform(post("/api/images/upload/{id}", user.id), Map.of()), 400,
                "The file has to be sent as multipart/form-data.", "/api/images/upload/" + user.id);
    }

    /** The server sends these through /error, which MockMvc does not do by itself. */
    @Test
    void errorsOutsideControllersHaveTheSameShapeWithoutDetails() throws Exception {
        for (Map.Entry<Integer, String> each : Map.of(401, "You have to log in.", 403, "You are not allowed to do this.",
                404, "Not found.", 500, "Unexpected server error.").entrySet()) {
            expectError(mockMvc.perform(get("/error")
                            .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, each.getKey())
                            .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/some/path")
                            .requestAttr(RequestDispatcher.ERROR_EXCEPTION, new IllegalStateException("secret detail"))),
                    each.getKey(), each.getValue(), "/some/path").andExpect(content().string(not(containsString("secret"))));
        }
    }

    @Test
    void errorIsJsonAlsoWhenAnotherTypeWasRequested() throws Exception {
        expectError(admin.perform(get("/api/images/download/999999").accept("image/png")), 404,
                "Image was not found.", "/api/images/download/999999");
    }

    @Test
    void accountWritesReturnSavedAccount() throws Exception {
        String login = "api-" + UUID.randomUUID();
        JsonNode created = json(register(login, login + "@example.com").andExpect(status().isOk()));
        assertFalse(created.has("password"));
        assertEquals(login + "@example.com", created.get("email").asText());
        assertEquals(0, created.get("balance").decimalValue().signum());
        assertEquals("[]", created.get("transferIdList").toString());
        long id = created.get("id").asLong();

        assertEquals("New", json(user.perform(put("/api/accounts/{id}", user.id),
                Map.of("firstName", "New", "lastName", "Name"))).get("firstName").asText());
        assertEquals("HR", json(admin.perform(put("/api/accounts/admin/{id}/role", id), "HR")).get("accountRole").asText());
        assertEquals("12.5", json(admin.perform(put("/api/accounts/admin/{id}/balance", id), Map.of("money", "12.50")))
                .get("balance").decimalValue().stripTrailingZeros().toPlainString());
        assertEquals("Inactive", json(admin.perform(put("/api/accounts/admin/{id}/status", id))).get("keyStatus").asText());
        assertEquals("Active", json(admin.perform(put("/api/accounts/admin/{id}/status", id))).get("keyStatus").asText());
        JsonNode deleted = json(admin.perform(delete("/api/accounts/{id}", id)).andExpect(status().isOk()));
        assertEquals("Inactive", deleted.get("keyStatus").asText());
        assertEquals(id, deleted.get("id").asLong());
    }

    @Test
    void otherWritesReturnSavedObject() throws Exception {
        JsonNode house = json(admin.perform(post("/api/houses"), Map.of("name", "A", "unitPrice", 10)).andExpect(status().isCreated()));
        long houseId = house.get("id").asLong();
        assertEquals("B", json(admin.perform(put("/api/houses/{id}", houseId), Map.of("name", "B", "unitPrice", 20))).get("name").asText());

        Map<String, String> dates = Map.of("startDate", LocalDate.now().toString(), "endDate", LocalDate.now().plusDays(2).toString());
        JsonNode reservation = json(user.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates).andExpect(status().isCreated()));
        assertEquals(40, reservation.get("totalPrice").asInt());
        assertEquals(houseId, reservation.get("houseId").asLong());
        user.perform(get("/api/reservations/{id}", reservation.get("id").asLong())).andExpect(status().isOk());
        user.perform(delete("/api/reservations/{id}", reservation.get("id").asLong()))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        admin.perform(delete("/api/houses/{id}", houseId)).andExpect(status().isNoContent()).andExpect(content().string(""));

        JsonNode image = json(uploadImage(TestFiles.png(2, 2)).andExpect(status().isOk()));
        assertEquals(user.id, image.get("accountId").asLong());
        user.perform(get("/api/images/download/{id}", image.get("id").asLong())).andExpect(status().isOk());

        JsonNode xml = json(admin.perform(multipart("/api/xml/upload")
                .file(new MockMultipartFile("xml", "a.xml", "text/xml", "<a/>".getBytes()))).andExpect(status().isOk()));
        assertEquals("a.xml", xml.get("name").asText());
        admin.perform(get("/api/xml/download/{id}", xml.get("id").asLong())).andExpect(status().isOk());
    }

    private ResultActions expectError(ResultActions result, int status, String message, String path) throws Exception {
        result.andExpect(status().is(status)).andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(status)).andExpect(jsonPath("$.error").isNotEmpty())
                .andExpect(jsonPath("$.message").value(message)).andExpect(jsonPath("$.path").value(path));
        JsonNode body = json(result);
        assertDoesNotThrow(() -> Instant.parse(body.get("timestamp").asText()));
        // "errors" is the only optional field.
        assertEquals(body.has("errors") ? 6 : 5, body.size(), body.toString());
        return result;
    }

    private ResultActions register(String login, String email) throws Exception {
        return mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(
                Map.of("login", login, "password", "some-password", "firstName", "A", "lastName", "B", "email", email))));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("login", user.login, "password", password))));
    }

    private ResultActions uploadImage(byte[] content) throws Exception {
        return user.perform(multipart("/api/images/upload/{id}", user.id)
                .file(new MockMultipartFile("image", "a.png", "image/png", content)));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
