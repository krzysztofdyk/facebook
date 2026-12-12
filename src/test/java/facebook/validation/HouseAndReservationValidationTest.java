package facebook.validation;

import facebook.enums.AccountRole;
import facebook.exeptions.InvalidFieldsException;
import facebook.house.House;
import facebook.house.HouseDto;
import facebook.house.HouseRepository;
import facebook.house.HouseService;
import facebook.reservation.Reservation;
import facebook.reservation.ReservationDto;
import facebook.reservation.ReservationRepository;
import facebook.reservation.ReservationService;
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
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static facebook.support.TestUsers.transferFrom;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class HouseAndReservationValidationTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private TestUsers users;
    @Autowired
    private HouseRepository houseRepository;
    @Autowired
    private HouseService houseService;
    @Autowired
    private ReservationRepository reservationRepository;
    @Autowired
    private ReservationService reservationService;

    private TestUser user;
    private TestUser admin;
    private long houseId;

    @BeforeEach
    void createData() throws Exception {
        user = users.create(AccountRole.Technican);
        admin = users.create(AccountRole.Admin);
        houseId = saveHouse(10L);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{}                                              | name      | Name is required.",
            "{}                                              | unitPrice | Price is required.",
            "{\"name\":\" \",\"unitPrice\":1}                | name      | Name is required.",
            "{\"name\":\"N\",\"unitPrice\":null}             | unitPrice | Price is required.",
            "{\"name\":\"N\",\"unitPrice\":-1}               | unitPrice | Price must be a whole number, zero or more.",
            "{\"name\":\"N\",\"unitPrice\":10.99}            | unitPrice | Price must be a whole number, zero or more.",
            "{\"name\":\"N\",\"unitPrice\":\"10.99\"}        | unitPrice | Price must be a whole number, zero or more.",
            "{\"name\":\"N\",\"unitPrice\":1e30}             | unitPrice | Price must be a whole number, zero or more.",
            "{\"name\":\"N\",\"unitPrice\":\"abc\"}          | unitPrice | The value has a wrong format.",
            "{\"name\":\"N\",\"unitPrice\":1,\"area\":50.5}  | area      | Area must be a whole number, zero or more.",
            "{\"name\":\"N\",\"unitPrice\":1,\"area\":-5}    | area      | Area must be a whole number, zero or more."})
    void wrongHouseIsRejectedAtCreationAndEdit(String json, String field, String message) throws Exception {
        long before = houseRepository.count();

        admin.perform(post("/api/houses").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors." + field).value(message))
                .andExpect(content().string(not(containsString("java"))));
        admin.perform(put("/api/houses/{id}", houseId).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors." + field).value(message));

        assertEquals(before, houseRepository.count());
        assertEquals(10L, houseRepository.findById(houseId).orElseThrow().getUnitPrice());
    }

    @Test
    void tooLongHouseTextsAreRejected() throws Exception {
        admin.perform(post("/api/houses"), Map.of("name", "n".repeat(256), "unitPrice", 1, "description", "d".repeat(256)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").value("Name is too long."))
                .andExpect(jsonPath("$.errors.description").value("Description is too long."));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "250, 250", "10.0, 10"})
    void wholePricesAreSavedUnchanged(BigDecimal sent, long saved) throws Exception {
        admin.perform(post("/api/houses"), Map.of("name", "N", "unitPrice", sent, "area", 40))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unitPrice").value(saved)).andExpect(jsonPath("$.area").value(40));
    }

    @Test
    void stayNeedsAtLeastOneNight() throws Exception {
        long id = saveReservation(5, 7);
        for (int end : new int[]{3, 2}) {
            reserve(3, end).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.endDate").value("End date must be later than start date."));
            user.perform(put("/api/reservations/{id}", id), dates(3, end)).andExpect(status().isBadRequest());
        }
        // Also on a day that is already taken.
        reserve(6, 6).andExpect(status().isBadRequest());

        assertEquals(1, reservationRepository.findAllByAccount_Id(user.id).size());
        reserve(3, 4).andExpect(status().isCreated()).andExpect(jsonPath("$.totalPrice").value(10));
    }

    @Test
    void wrongDatesNameTheField() throws Exception {
        String url = "/api/reservations/" + user.id + "/" + houseId;
        user.perform(post(url), Map.of()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.startDate").value("Start date is required."))
                .andExpect(jsonPath("$.errors.endDate").value("End date is required."));
        user.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{\"startDate\":null,\"endDate\":\"2030-01-01\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.startDate").value("Start date is required."));
        for (String field : new String[]{"startDate", "endDate"}) {
            Map<String, String> body = new HashMap<>(dates(1, 2));
            body.put(field, "12.05.2027");
            user.perform(post(url), body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors." + field).value("The value has a wrong format."));
        }
        user.perform(post(url), Map.of("startDate", TODAY.toString(), "endDate", "+10000-01-01")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.endDate").value("End date is too late."));
    }

    /** New stays start today at the earliest; a stay that has started keeps its start date but may be changed. */
    @Test
    void pastDates() throws Exception {
        reserve(-1, 2).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.startDate").value("Start date cannot be in the past."));
        reserve(0, 1).andExpect(status().isCreated());

        long started = saveReservation(-5, -1);
        user.perform(put("/api/reservations/{id}", started), dates(-4, -1)).andExpect(status().isBadRequest());
        user.perform(put("/api/reservations/{id}", started), dates(-5, 0)).andExpect(status().isAccepted());
    }

    @Test
    void inactiveAccountCannotReserveOrChangeButReservationCanBeDeleted() throws Exception {
        long id = saveReservation(5, 7);
        admin.perform(delete("/api/accounts/{id}", user.id)).andExpect(status().isOk());

        admin.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates(1, 2)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The account is inactive."));
        admin.perform(put("/api/reservations/{id}", id), dates(5, 8)).andExpect(status().isConflict());
        assertEquals(TODAY.plusDays(7), reservationRepository.findById(id).orElseThrow().getEndDate());
        admin.perform(delete("/api/reservations/{id}", id)).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @ValueSource(longs = {-5, Long.MIN_VALUE})
    void oldHouseWithoutValidPriceIsNotReserved(long price) throws Exception {
        houseId = saveHouse(price == Long.MIN_VALUE ? null : price);

        reserve(1, 2).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The house has no valid price, so it cannot be reserved."));
    }

    @Test
    void tooLargeTotalPriceIsRejected() throws Exception {
        houseId = saveHouse(Long.MAX_VALUE);

        reserve(1, 3).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("The total price is too large."));
    }

    @Test
    void servicesAreProtectedWithoutControllers() {
        assertThrows(InvalidFieldsException.class, () -> houseService.createHouse(new HouseDto()));
        assertThrows(InvalidFieldsException.class, () -> houseService.updateHouse(houseId,
                HouseDto.builder().name("N").unitPrice(new BigDecimal("1.5")).build()));
        assertThrows(InvalidFieldsException.class, () -> reservationService.createReservation(user.id, houseId,
                new ReservationDto(TODAY.plusDays(1), TODAY.plusDays(1))));
    }

    @Test
    void messagesAreReadable() throws Exception {
        saveReservation(5, 7);
        admin.perform(delete("/api/houses/{id}", houseId)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The house has reservations, so it cannot be deleted."));
        admin.perform(get("/api/transfers/999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Transfer was not found."));
        user.perform(transferFrom(user), Map.of("amount", 0, "currency", "PLN", "toAccountId", admin.id))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Amount must be positive."));
    }

    private ResultActions reserve(int from, int to) throws Exception {
        return user.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates(from, to));
    }

    private long saveReservation(int from, int to) {
        return reservationRepository.save(Reservation.builder().account(users.reload(user))
                .house(houseRepository.findById(houseId).orElseThrow()).totalPrice(1L)
                .startDate(TODAY.plusDays(from)).endDate(TODAY.plusDays(to)).build()).getId();
    }

    private long saveHouse(Long unitPrice) {
        return houseRepository.save(House.builder().name("H").unitPrice(unitPrice).build()).getId();
    }

    private static Map<String, String> dates(int from, int to) {
        return Map.of("startDate", TODAY.plusDays(from).toString(), "endDate", TODAY.plusDays(to).toString());
    }
}
