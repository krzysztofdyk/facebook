package facebook.reservation;

import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.house.House;
import facebook.house.HouseRepository;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@H2IntegrationTest
class ReservationTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private TestUsers users;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private HouseRepository houseRepository;
    @Autowired
    private ReservationRepository reservationRepository;
    @Autowired
    private TransactionTemplate transaction;

    private TestUser user;
    private TestUser admin;
    private long houseId;

    @BeforeEach
    void createData() throws Exception {
        user = users.create(AccountRole.Technican);
        admin = users.create(AccountRole.Admin);
        // More houses than reservations, so the ids cannot match by accident.
        houseRepository.saveAll(List.of(house(1), house(1), house(1)));
        houseId = houseRepository.save(house(10)).getId();
    }

    @Test
    void returnsRealAccountAndHouseIds() throws Exception {
        long id = reserve(1, 3);

        user.perform(get("/api/reservations/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.accountId").value(user.id))
                .andExpect(jsonPath("$.houseId").value(houseId))
                .andExpect(jsonPath("$.totalPrice").value(20));
    }

    @Test
    void editIsSavedWithNewPrice() throws Exception {
        long id = reserve(1, 3);

        update(id, 2, 7).andExpect(status().isAccepted()).andExpect(jsonPath("$.totalPrice").value(50))
                .andExpect(jsonPath("$.accountId").value(user.id));

        Reservation saved = reservationRepository.findById(id).orElseThrow();
        assertEquals(TODAY.plusDays(2), saved.getStartDate());
        assertEquals(TODAY.plusDays(7), saved.getEndDate());
        assertEquals(50L, saved.getTotalPrice());
    }

    @Test
    void wrongDatesAreRejectedAndNotSaved() throws Exception {
        long id = reserve(1, 3);

        update(id, 5, 4).andExpect(status().isBadRequest());
        update(id, -1, 4).andExpect(status().isBadRequest());
        user.perform(put("/api/reservations/{id}", id), Map.of()).andExpect(status().isBadRequest());
        user.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates(-1, 4)).andExpect(status().isBadRequest());

        assertEquals(TODAY.plusDays(1), reservationRepository.findById(id).orElseThrow().getStartDate());
    }

    @Test
    void startedStayCanBeExtended() throws Exception {
        long id = save(houseRepository.findById(houseId).orElseThrow(), -2, 1, 30);

        update(id, -2, 3).andExpect(status().isAccepted()).andExpect(jsonPath("$.totalPrice").value(50));
    }

    @Test
    void oldReservationWithoutHouseStillWorks() throws Exception {
        long id = save(null, 1, 3, 14);

        user.perform(get("/api/reservations")).andExpect(status().isOk()).andExpect(jsonPath("$[0].houseId").value(nullValue()));
        update(id, 1, 4).andExpect(status().isAccepted()).andExpect(jsonPath("$.totalPrice").value(21));
    }

    @Test
    void houseCanHaveManyReservationsAndIsThenNotDeleted() throws Exception {
        reserve(1, 3);
        reserve(5, 6);

        user.perform(get("/api/houses")).andExpect(status().isOk());
        admin.perform(delete("/api/houses/{id}", houseId)).andExpect(status().isConflict());
    }

    @Test
    void overlappingReservationIsRejected() throws Exception {
        reserve(5, 10);
        TestUser other = users.create(AccountRole.HR);

        for (int[] days : new int[][]{{5, 10}, {6, 8}, {4, 11}, {3, 6}, {9, 12}, {7, 7}}) {
            other.perform(post("/api/reservations/{a}/{h}", other.id, houseId), dates(days[0], days[1]))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("The house is already reserved on these dates."));
        }
        assertEquals(0, reservationRepository.findAllByAccount_Id(other.id).size());
    }

    @Test
    void neighbouringDaysAndOtherHousesAreFree() throws Exception {
        reserve(5, 10);
        reserve(2, 5);
        reserve(10, 12);
        long otherHouse = houseRepository.save(house(1)).getId();

        user.perform(post("/api/reservations/{a}/{h}", user.id, otherHouse), dates(5, 10)).andExpect(status().isCreated());
    }

    @Test
    void editCannotOverlapAnotherReservationButMayOverlapItself() throws Exception {
        reserve(5, 10);
        long id = reserve(1, 4);

        update(id, 2, 6).andExpect(status().isConflict());
        assertEquals(TODAY.plusDays(4), reservationRepository.findById(id).orElseThrow().getEndDate());
        update(id, 2, 5).andExpect(status().isAccepted());
    }

    @Test
    void deletedReservationFreesTheHouse() throws Exception {
        long id = reserve(5, 10);
        user.perform(delete("/api/reservations/{id}", id)).andExpect(status().isNoContent());

        reserve(5, 10);
    }

    @Test
    void parallelReservationsOfOneHouseGiveOne() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            int from = 5 + i % 3;
            futures.add(executor.submit(() -> {
                start.await();
                return user.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates(from, 10))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        executor.shutdown();

        assertEquals(1, Collections.frequency(statuses, 201), statuses.toString());
        assertEquals(7, Collections.frequency(statuses, 409), statuses.toString());
        assertEquals(1, reservationRepository.findAllByAccount_Id(user.id).size());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void requestWaitsForAnotherUnfinishedReservationOfTheHouse(boolean edit) throws Exception {
        long edited = reserve(1, 3);
        MockHttpServletRequestBuilder request = edit ? put("/api/reservations/{id}", edited)
                : post("/api/reservations/{a}/{h}", user.id, houseId);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> answer = transaction.execute(status -> {
                House locked = houseRepository.findByIdForUpdate(houseId).orElseThrow();
                save(locked, 5, 10, 50);
                reservationRepository.flush();
                Future<Integer> future = executor.submit(
                        () -> user.perform(request, dates(6, 8)).andReturn().getResponse().getStatus());
                assertThrows(TimeoutException.class, () -> future.get(2, TimeUnit.SECONDS));
                return future;
            });

            assertEquals(409, answer.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void missingDataGivesNotFound() throws Exception {
        admin.perform(get("/api/reservations/999999")).andExpect(status().isNotFound());
        admin.perform(delete("/api/reservations/999999")).andExpect(status().isNotFound());
        admin.perform(put("/api/reservations/999999"), dates(1, 2)).andExpect(status().isNotFound());
        user.perform(post("/api/reservations/{a}/999999", user.id), dates(1, 2)).andExpect(status().isNotFound());
    }

    private long reserve(int from, int to) throws Exception {
        user.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates(from, to)).andExpect(status().isCreated());
        List<Reservation> all = reservationRepository.findAllByAccount_Id(user.id);
        return all.get(all.size() - 1).getId();
    }

    private long save(House house, int from, int to, long price) {
        return reservationRepository.save(Reservation.builder().account(accountRepository.getById(user.id)).house(house)
                .startDate(TODAY.plusDays(from)).endDate(TODAY.plusDays(to)).totalPrice(price).build()).getId();
    }

    private ResultActions update(long id, int from, int to) throws Exception {
        return user.perform(put("/api/reservations/{id}", id), dates(from, to));
    }

    private static Map<String, String> dates(int from, int to) {
        return Map.of("startDate", TODAY.plusDays(from).toString(), "endDate", TODAY.plusDays(to).toString());
    }

    private static House house(long unitPrice) {
        return House.builder().name("H").unitPrice(unitPrice).build();
    }
}
