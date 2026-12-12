package facebook.exeptions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.house.House;
import facebook.house.HouseRepository;
import facebook.jwt.JWTUtility;
import facebook.jwt.JwtResponse;
import facebook.reservation.Reservation;
import facebook.reservation.ReservationRepository;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import facebook.transfer.Transfer;
import facebook.transfer.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static facebook.support.TestUsers.transferFrom;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exact fields of every response, so that no change breaks the frontend or reveals data unnoticed. */
@H2IntegrationTest
class ResponseContractTest {

    private static final Set<String> ACCOUNT = Set.of("id", "login", "imageId", "keyStatus", "firstName", "lastName", "email",
            "city", "accountStatus", "accountRole", "available", "balance", "currency", "transferIdList");
    private static final Set<String> SUMMARY = Set.of("id", "firstName", "lastName", "currency");
    private static final Set<String> TRANSFER = Set.of("id", "title", "amount", "currency", "fromAccountId", "toAccountId",
            "fromAccount", "toAccount", "createdAt", "localDate", "localTime");
    private static final Set<String> HOUSE = Set.of("id", "name", "unitPrice", "area", "description");
    private static final Set<String> RESERVATION = Set.of("id", "startDate", "endDate", "totalPrice", "accountId", "houseId",
            "houseName", "nights");
    private static final Set<String> LOGIN = Set.of("idJava", "loginJava", "jwtTokenJava", "token", "expiresAt", "role");

    @Autowired
    private TestUsers users;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JWTUtility jwtUtility;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private TransferRepository transferRepository;
    @Autowired
    private HouseRepository houseRepository;
    @Autowired
    private ReservationRepository reservationRepository;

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
    void accountHasLoginEverywhere() throws Exception {
        for (JsonNode account : List.of(
                json(user.perform(get("/api/accounts/me"))),
                json(user.perform(get("/api/accounts/{login}", user.login))),
                json(user.perform(put("/api/accounts/{id}", user.id), Map.of("firstName", "A", "lastName", "B"))),
                json(admin.perform(put("/api/accounts/admin/{id}/role", user.id), "HR")),
                find(json(admin.perform(get("/api/accounts"))), user.id))) {
            assertFields(ACCOUNT, account);
            assertEquals(user.login, account.get("login").asText());
        }
    }

    /** A client gets the login from the list and opens the account with it. */
    @Test
    void administratorCanOpenAccountFoundOnTheList() throws Exception {
        String login = find(json(admin.perform(get("/api/accounts"))), receiver.id).get("login").asText();

        assertEquals(receiver.id, json(admin.perform(get("/api/accounts/{login}", login))).get("id").asLong());
    }

    @Test
    void transferShowsBothSidesWithoutPrivateData() throws Exception {
        Instant before = Instant.now().minusSeconds(1);
        JsonNode created = json(user.perform(transferFrom(user), Map.of("title", "t", "amount", 10.5, "currency", "PLN",
                "toAccountId", receiver.id)).andExpect(status().isCreated()));
        String url = "/api/transfers/" + created.get("id").asLong();
        JsonNode read = json(receiver.perform(get(url)));
        JsonNode listed = find(json(user.perform(get("/api/transfers"))), created.get("id").asLong());
        JsonNode edited = json(user.perform(put(url), Map.of("title", "new")));

        for (JsonNode transfer : List.of(created, read, listed, edited)) {
            assertFields(TRANSFER, transfer);
            assertFields(SUMMARY, transfer.get("fromAccount"));
            assertFields(SUMMARY, transfer.get("toAccount"));
            assertEquals(user.id, transfer.get("fromAccountId").asLong());
            assertEquals(user.id, transfer.get("fromAccount").get("id").asLong());
            assertEquals(receiver.id, transfer.get("toAccountId").asLong());
            assertEquals(receiver.id, transfer.get("toAccount").get("id").asLong());
            assertEquals("Test", transfer.get("toAccount").get("firstName").asText());
            assertEquals("User", transfer.get("toAccount").get("lastName").asText());
            assertEquals("PLN", transfer.get("toAccount").get("currency").asText());
            assertEquals(created.get("createdAt"), transfer.get("createdAt"));
        }
        Instant createdAt = Instant.parse(created.get("createdAt").asText());
        assertTrue(!createdAt.isBefore(before) && !createdAt.isAfter(Instant.now()), createdAt.toString());
    }

    @Test
    void createdAtIsTheStoredServerTimeInUtc() throws Exception {
        LocalDate date = LocalDate.of(2024, 7, 1);
        LocalTime time = LocalTime.of(0, 30, 15);
        long withTime = saveTransfer(date, time);
        long withoutTime = saveTransfer(null, null);

        JsonNode transfer = json(user.perform(get("/api/transfers/{id}", withTime)));
        assertEquals(date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toString(), transfer.get("createdAt").asText());
        assertEquals("2024-07-01", transfer.get("localDate").asText());
        assertEquals("00:30:15", transfer.get("localTime").asText());
        assertTrue(json(user.perform(get("/api/transfers/{id}", withoutTime))).get("createdAt").isNull());
    }

    @Test
    void houseHasTheSameFieldsAsBefore() throws Exception {
        Map<String, Object> body = Map.of("name", "A", "unitPrice", 10, "area", 50, "description", "d");
        JsonNode created = json(admin.perform(post("/api/houses"), body).andExpect(status().isCreated()));
        JsonNode edited = json(admin.perform(put("/api/houses/{id}", created.get("id").asLong()), body));
        JsonNode listed = find(json(user.perform(get("/api/houses"))), created.get("id").asLong());

        for (JsonNode house : List.of(created, edited, listed)) {
            assertFields(HOUSE, house);
            assertEquals("A", house.get("name").asText());
            assertEquals(10, house.get("unitPrice").asLong());
            assertEquals(50, house.get("area").asLong());
            assertEquals("d", house.get("description").asText());
        }
    }

    @Test
    void reservationShowsHouseNameAndNights() throws Exception {
        long houseId = houseRepository.save(House.builder().name("Lake").unitPrice(10L).build()).getId();
        LocalDate start = LocalDate.now().plusDays(1);
        JsonNode created = json(user.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates(start, 3)));
        String url = "/api/reservations/" + created.get("id").asLong();

        for (JsonNode reservation : List.of(created, json(user.perform(get(url))), json(user.perform(get("/api/reservations"))).get(0))) {
            assertFields(RESERVATION, reservation);
            assertEquals("Lake", reservation.get("houseName").asText());
            assertEquals(3, reservation.get("nights").asInt());
            assertEquals(30, reservation.get("totalPrice").asInt());
        }
        assertEquals(5, json(user.perform(put(url), dates(start, 5))).get("nights").asInt());
    }

    @Test
    void oldReservationWithoutHouseHasNoHouseName() throws Exception {
        long id = reservationRepository.save(Reservation.builder().account(accountRepository.getById(user.id)).totalPrice(1L)
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(2)).build()).getId();

        JsonNode reservation = json(user.perform(get("/api/reservations/{id}", id)));
        assertFields(RESERVATION, reservation);
        assertTrue(reservation.get("houseName").isNull());
        assertEquals(2, reservation.get("nights").asInt());
    }

    @Test
    void loginAnswersWithWorkingTokenItsExpiryAndRole() throws Exception {
        for (TestUser each : List.of(user, receiver, admin)) {
            JsonNode login = json(mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("login", each.login, "password", TestUsers.PASSWORD)))));

            assertFields(LOGIN, login);
            String token = login.get("token").asText();
            assertEquals(token, login.get("jwtTokenJava").asText());
            assertEquals(each.id.toString(), login.get("idJava").asText());
            assertEquals(each.login, login.get("loginJava").asText());
            assertEquals(each == admin ? "ADMIN" : "USER", login.get("role").asText());
            Instant expiresAt = Instant.parse(login.get("expiresAt").asText());
            assertEquals(jwtUtility.getExpirationDateFromToken(token).toInstant(), expiresAt);
            assertTrue(expiresAt.isAfter(Instant.now()));
            mockMvc.perform(get("/api/accounts/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        }
    }

    @Test
    void tokenIsNotPrintedInLogs() {
        assertFalse(new JwtResponse("1", "a", "secret-1", "secret-2", Instant.now(), "USER").toString().contains("secret"));
    }

    private long saveTransfer(LocalDate date, LocalTime time) {
        return transferRepository.save(Transfer.builder().title("t").amount(1L).currency("PLN")
                .fromAccount(accountRepository.getById(user.id)).toAccount(accountRepository.getById(receiver.id))
                .localDate(date).localTime(time).build()).getId();
    }

    private static Map<String, String> dates(LocalDate start, int nights) {
        return Map.of("startDate", start.toString(), "endDate", start.plusDays(nights).toString());
    }

    private static void assertFields(Set<String> expected, JsonNode node) {
        Set<String> actual = new TreeSet<>();
        node.fieldNames().forEachRemaining(actual::add);
        assertEquals(new TreeSet<>(expected), actual);
    }

    private static JsonNode find(JsonNode list, long id) {
        for (JsonNode each : list) {
            if (each.get("id").asLong() == id) {
                return each;
            }
        }
        throw new AssertionError("No element with id " + id);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
