package facebook.access;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import facebook.house.House;
import facebook.house.HouseRepository;
import facebook.reservation.Reservation;
import facebook.reservation.ReservationRepository;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static facebook.support.TestUsers.transferFrom;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Choosing a receiver, balance history, password change and other operations needed by the frontend. */
@H2IntegrationTest
class FrontendEndpointsTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private TestUsers users;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private HouseRepository houseRepository;
    @Autowired
    private ReservationRepository reservationRepository;

    private TestUser user;
    private TestUser other;
    private TestUser admin;

    @BeforeEach
    void createUsers() throws Exception {
        user = users.create(AccountRole.Technican);
        other = users.create(AccountRole.HR);
        admin = users.create(AccountRole.Admin);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/accounts/lookup?login=x", "/api/accounts/id/1", "/api/accounts/1/balance-operations",
            "/api/houses/1", "/api/houses/1/reserved-dates", "/api/transfers/summary", "/transfers/summary"})
    void newAddressesNeedLogin(String url) throws Exception {
        mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
    }

    @Test
    void lookupFindsReceiverByExactLoginAndShowsOnlySummary() throws Exception {
        JsonNode found = json(lookup(other.login).andExpect(status().isOk()));
        assertEquals(objectMapper.readTree("{\"id\":" + other.id
                + ",\"firstName\":\"Test\",\"lastName\":\"User\",\"currency\":\"PLN\"}"), found);
        user.perform(transferFrom(user), Map.of("amount", 1, "currency", found.get("currency").asText(),
                "toAccountId", found.get("id").asLong())).andExpect(status().isCreated());

        lookup(other.login.substring(0, 10)).andExpect(status().isNotFound());
        lookup(other.login.toUpperCase()).andExpect(status().isNotFound());
        lookup("%").andExpect(status().isNotFound());
        lookup("").andExpect(status().isNotFound());
        user.perform(get("/api/accounts/lookup")).andExpect(status().isBadRequest());
        setStatus(other.id, "Inactive").andExpect(status().isOk());
        lookup(other.login).andExpect(status().isNotFound());
    }

    @Test
    void accountByIdIsForOwnerAndAdministrator() throws Exception {
        String url = "/api/accounts/id/" + user.id;
        user.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.login").value(user.login));
        admin.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(user.id));
        other.perform(get(url)).andExpect(status().isForbidden());
        admin.perform(get("/api/accounts/id/999999")).andExpect(status().isNotFound());
        admin.perform(get("/api/accounts/id/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void balanceOperationsShowEveryChangeToOwnerAndAdministrator() throws Exception {
        admin.perform(put("/api/accounts/admin/{id}/balance", user.id), Map.of("money", "-5.25")).andExpect(status().isOk());
        long transferId = json(user.perform(transferFrom(user), Map.of("amount", 10, "currency", "PLN", "toAccountId", other.id)))
                .get("id").asLong();
        String url = "/api/accounts/" + user.id + "/balance-operations";

        for (TestUser reader : List.of(user, admin)) {
            JsonNode operations = json(reader.perform(get(url)).andExpect(status().isOk()));
            assertEquals(2, operations.size());
            assertOperation(operations.get(0), "ADMIN_ADJUSTMENT", "-5.25", "94.75");
            assertTrue(operations.get(0).get("transferId").isNull());
            assertOperation(operations.get(1), "TRANSFER_OUT", "-10.00", "84.75");
            assertEquals(transferId, operations.get(1).get("transferId").asLong());
        }
        JsonNode received = json(other.perform(get("/api/accounts/{id}/balance-operations", other.id)));
        assertOperation(received.get(0), "TRANSFER_IN", "10.00", "110.00");
        other.perform(get(url)).andExpect(status().isForbidden());
        admin.perform(get("/api/accounts/999999/balance-operations")).andExpect(status().isNotFound());
    }

    @Test
    void passwordIsChangedAfterGivingTheCurrentOne() throws Exception {
        changePassword(TestUsers.PASSWORD, "brand-new-pass", "10.1.0.1").andExpect(status().isNoContent());

        String stored = users.reload(user).getPassword();
        assertTrue(stored.startsWith("$2") && passwordEncoder.matches("brand-new-pass", stored));
        login(TestUsers.PASSWORD, "10.1.0.2").andExpect(status().isUnauthorized());
        login("brand-new-pass", "10.1.0.2").andExpect(status().isOk());
        assertTrue(passwordEncoder.matches(TestUsers.PASSWORD, users.reload(other).getPassword()));
        mockMvc.perform(put("/api/accounts/me/password").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordChangeIsRejected() throws Exception {
        String before = users.reload(user).getPassword();

        changePassword("wrong-one", "brand-new-pass", "10.2.0.1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").value("Current password is wrong."));
        changePassword(TestUsers.PASSWORD, "short", "10.2.0.1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").value("Password must have at least 8 characters."));
        changePassword(null, null, "10.2.0.1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currentPassword").exists()).andExpect(jsonPath("$.errors.newPassword").exists());

        assertEquals(before, users.reload(user).getPassword());
    }

    @Test
    void guessingTheCurrentPasswordIsLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            changePassword("guess-" + i, "brand-new-pass", "10.3.0.1").andExpect(status().isBadRequest());
        }
        changePassword(TestUsers.PASSWORD, "brand-new-pass", "10.3.0.1").andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        assertTrue(passwordEncoder.matches(TestUsers.PASSWORD, users.reload(user).getPassword()));
        changePassword(TestUsers.PASSWORD, "brand-new-pass", "10.3.0.2").andExpect(status().isNoContent());
    }

    @Test
    void statusIsSetAndRepeatingDoesNotUndoIt() throws Exception {
        for (int i = 0; i < 2; i++) {
            setStatus(user.id, "Inactive").andExpect(status().isOk()).andExpect(jsonPath("$.keyStatus").value("Inactive"));
        }
        user.perform(get("/api/accounts/me")).andExpect(status().isUnauthorized());
        setStatus(user.id, "Active").andExpect(status().isOk());
        assertEquals(KeyStatus.Active, users.reload(user).getKeyStatus());

        setStatus(user.id, "Deleted").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Parameter 'status' has a wrong value."));
        setStatus(admin.id, "Inactive").andExpect(status().isConflict());
        setStatus(999_999L, "Active").andExpect(status().isNotFound());
        user.perform(put("/api/accounts/admin/{id}/status/Inactive", other.id)).andExpect(status().isForbidden());
    }

    @Test
    void houseIsReadByIdAndMissingOneIsNotFound() throws Exception {
        long id = saveHouse();
        user.perform(get("/api/houses/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.name").value("H"));
        user.perform(get("/api/houses/999999")).andExpect(status().isNotFound());
        user.perform(get("/api/houses/999999/reserved-dates")).andExpect(status().isNotFound());
    }

    @Test
    void reservedDatesAreCurrentAndFutureStaysWithoutGuests() throws Exception {
        long house = saveHouse();
        long another = saveHouse();
        saveReservation(house, 10, 12);
        saveReservation(house, -1, 2);
        saveReservation(house, -5, -2);
        saveReservation(house, -2, 0);
        saveReservation(another, 3, 4);

        JsonNode dates = json(other.perform(get("/api/houses/{id}/reserved-dates", house)).andExpect(status().isOk()));

        JsonNode expected = objectMapper.valueToTree(List.of(
                Map.of("startDate", TODAY.minusDays(1).toString(), "endDate", TODAY.plusDays(2).toString()),
                Map.of("startDate", TODAY.plusDays(10).toString(), "endDate", TODAY.plusDays(12).toString())));
        assertEquals(expected, dates);
    }

    @Test
    void summaryKeepsCurrenciesApartAndCoversOnlyVisibleTransfers() throws Exception {
        TestUser japanese = users.create(AccountRole.HR, "JPY", 1000L);
        TestUser japaneseReceiver = users.create(AccountRole.HR, "JPY", 0L);
        assertEquals("[]", raw(user.perform(get("/api/transfers/summary"))));
        send(user, other, 10.5, "PLN");
        send(other, user, 2, "PLN");
        send(japanese, japaneseReceiver, 300, "JPY");

        assertEquals("[{\"currency\":\"PLN\",\"total\":12.50,\"count\":2}]", raw(user.perform(get("/api/transfers/summary"))));
        assertEquals("[{\"currency\":\"JPY\",\"total\":300,\"count\":1}]", raw(japanese.perform(get("/transfers/summary"))));
        JsonNode all = json(admin.perform(get("/api/transfers/summary")).andExpect(status().isOk()));
        assertTrue(all.findValuesAsText("currency").containsAll(List.of("JPY", "PLN")), all.toString());
    }

    private static void assertOperation(JsonNode operation, String type, String amount, String balanceAfter) {
        assertEquals(7, operation.size(), operation.toString());
        assertEquals(type, operation.get("type").asText());
        assertEquals(0, operation.get("amount").decimalValue().compareTo(new BigDecimal(amount)), operation.toString());
        assertEquals(0, operation.get("balanceAfter").decimalValue().compareTo(new BigDecimal(balanceAfter)), operation.toString());
        assertEquals("PLN", operation.get("currency").asText());
        assertTrue(Instant.parse(operation.get("performedAt").asText()).isAfter(Instant.now().minusSeconds(60)));
    }

    private static void send(TestUser from, TestUser to, Number amount, String currency) throws Exception {
        from.perform(transferFrom(from), Map.of("amount", amount, "currency", currency, "toAccountId", to.id))
                .andExpect(status().isCreated());
    }

    private ResultActions lookup(String login) throws Exception {
        return user.perform(get("/api/accounts/lookup").param("login", login));
    }

    private ResultActions setStatus(Long id, String status) throws Exception {
        return admin.perform(put("/api/accounts/admin/{id}/status/{status}", id, status));
    }

    private ResultActions changePassword(String current, String changed, String address) throws Exception {
        Map<String, String> body = new HashMap<>();
        body.put("currentPassword", current);
        body.put("newPassword", changed);
        return user.perform(from(put("/api/accounts/me/password"), address), body);
    }

    private ResultActions login(String password, String address) throws Exception {
        return mockMvc.perform(from(post("/authenticate"), address).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("login", user.login, "password", password))));
    }

    private static MockHttpServletRequestBuilder from(MockHttpServletRequestBuilder builder, String address) {
        return builder.with(request -> {
            request.setRemoteAddr(address);
            return request;
        });
    }

    private long saveHouse() {
        return houseRepository.save(House.builder().name("H").unitPrice(1L).build()).getId();
    }

    private void saveReservation(long house, int from, int to) {
        reservationRepository.save(Reservation.builder().account(users.reload(user)).totalPrice(1L)
                .house(houseRepository.findById(house).orElseThrow())
                .startDate(TODAY.plusDays(from)).endDate(TODAY.plusDays(to)).build());
    }

    private static String raw(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(raw(result));
    }
}
