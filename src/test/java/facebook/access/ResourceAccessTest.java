package facebook.access;

import facebook.account.AccountRepository;
import facebook.enums.AccountRole;
import facebook.house.House;
import facebook.house.HouseRepository;
import facebook.image.Image;
import facebook.image.ImageRepository;
import facebook.image.ImageService;
import facebook.reservation.Reservation;
import facebook.reservation.ReservationRepository;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDate;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** ImageService is mocked because the real one writes downloaded files to drive D. */
@H2IntegrationTest
class ResourceAccessTest {

    private static final Map<String, Object> HOUSE = Map.of("name", "House", "unitPrice", 10, "area", 50);

    @Autowired
    private TestUsers users;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private HouseRepository houseRepository;
    @Autowired
    private ReservationRepository reservationRepository;
    @Autowired
    private ImageRepository imageRepository;
    @MockBean
    private ImageService imageService;

    private TestUser owner;
    private TestUser stranger;
    private TestUser admin;

    @BeforeEach
    void createUsers() throws Exception {
        owner = users.create(AccountRole.Technican);
        stranger = users.create(AccountRole.HR);
        admin = users.create(AccountRole.Admin);
    }

    @Test
    void onlyAdminChangesHouses() throws Exception {
        long houseId = houseRepository.save(House.builder().name("Old").unitPrice(1L).build()).getId();

        owner.perform(get("/api/houses")).andExpect(status().isOk());
        owner.perform(post("/api/houses"), HOUSE).andExpect(status().isForbidden());
        owner.perform(put("/api/houses/{id}", houseId), HOUSE).andExpect(status().isForbidden());
        owner.perform(delete("/api/houses/{id}", houseId)).andExpect(status().isForbidden());
        assertEquals("Old", houseRepository.findById(houseId).orElseThrow().getName());

        admin.perform(post("/api/houses"), HOUSE).andExpect(status().isCreated());
        admin.perform(put("/api/houses/{id}", houseId), HOUSE).andExpect(status().isOk());
        admin.perform(delete("/api/houses/{id}", houseId)).andExpect(status().isNoContent());
        assertFalse(houseRepository.existsById(houseId));
    }

    @Test
    void reservationsBelongToTheirAccount() throws Exception {
        long houseId = houseRepository.save(House.builder().name("H").unitPrice(1L).build()).getId();
        long reservationId = reservationRepository.save(Reservation.builder()
                .account(accountRepository.getById(owner.id)).totalPrice(1L)
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(1)).build()).getId();
        Map<String, String> dates = Map.of("startDate", LocalDate.now().toString(),
                "endDate", LocalDate.now().plusDays(2).toString());

        stranger.perform(post("/api/reservations/{account}/{house}", owner.id, houseId), dates).andExpect(status().isForbidden());
        stranger.perform(get("/api/reservations/{id}", reservationId)).andExpect(status().isForbidden());
        stranger.perform(put("/api/reservations/{id}", reservationId), dates).andExpect(status().isForbidden());
        stranger.perform(delete("/api/reservations/{id}", reservationId)).andExpect(status().isForbidden());
        stranger.perform(get("/api/reservations")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        assertTrue(reservationRepository.existsById(reservationId));

        stranger.perform(post("/api/reservations/{account}/{house}", stranger.id, houseId), dates).andExpect(status().isCreated());
        owner.perform(get("/api/reservations")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(reservationId));
        admin.perform(get("/api/reservations/{id}", reservationId)).andExpect(status().isOk());
        owner.perform(delete("/api/reservations/{id}", reservationId)).andExpect(status().isNoContent());
    }

    @Test
    void imagesBelongToTheirAccount() throws Exception {
        long imageId = imageRepository.save(Image.builder().imageName("a.jpg").imageByte(new byte[]{1})
                .account(accountRepository.getById(owner.id)).build()).getId();
        MockMultipartFile file = new MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[]{1});

        stranger.perform(get("/api/images")).andExpect(status().isForbidden());
        stranger.perform(get("/api/images/download/{id}", imageId)).andExpect(status().isForbidden());
        stranger.perform(multipart("/api/images/upload/{id}", owner.id).file(file)).andExpect(status().isForbidden());
        verifyNoInteractions(imageService);

        owner.perform(get("/api/images/download/{id}", imageId)).andExpect(status().isOk());
        owner.perform(multipart("/api/images/upload/{id}", owner.id).file(file)).andExpect(status().isOk());
        admin.perform(get("/api/images")).andExpect(status().isOk());
        admin.perform(get("/api/images/download/{id}", imageId)).andExpect(status().isOk());
        verify(imageService).uploadImage(any(), eq(owner.id));
    }

    @Test
    void onlyAdminUsesXmlFiles() throws Exception {
        MockMultipartFile file = new MockMultipartFile("xml", "a.xml", "text/xml", "<a/>".getBytes());

        owner.perform(get("/api/xml")).andExpect(status().isForbidden());
        owner.perform(get("/api/xml/json/1")).andExpect(status().isForbidden());
        owner.perform(get("/api/xml/download/1")).andExpect(status().isForbidden());
        owner.perform(multipart("/api/xml/upload").file(file)).andExpect(status().isForbidden());

        admin.perform(multipart("/api/xml/upload").file(file)).andExpect(status().isOk());
        admin.perform(get("/api/xml")).andExpect(status().isOk());
    }
}
