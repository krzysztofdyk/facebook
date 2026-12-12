package facebook.files;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import facebook.enums.AccountRole;
import facebook.image.Image;
import facebook.support.H2IntegrationTest;
import facebook.support.TestFiles;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import facebook.xml.Xml;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.imageio.ImageIO;
import javax.persistence.EntityManagerFactory;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static facebook.support.TestUsers.transferFrom;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Upload, download, replacement and deletion, and that nothing else reads file content. */
@H2IntegrationTest
class FileLifecycleTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private TestUser user;
    private TestUser stranger;
    private TestUser admin;

    @BeforeEach
    void createUsers() throws Exception {
        user = users.create(AccountRole.Technican);
        stranger = users.create(AccountRole.HR);
        admin = users.create(AccountRole.Admin);
    }

    @Test
    void ordinaryRequestsNeverReadFileContent() throws Exception {
        for (TestUser each : new TestUser[]{user, stranger, admin}) {
            upload(each, TestFiles.png(2, 2)).andExpect(status().isOk());
        }
        uploadXml("<a/>").andExpect(status().isOk());
        jdbc.update("INSERT INTO house (name, unit_price) VALUES ('files', 10)");
        Long houseId = jdbc.queryForObject("SELECT MAX(id) FROM house", Long.class);
        Map<String, String> dates = Map.of("startDate", LocalDate.now().toString(), "endDate", LocalDate.now().plusDays(2).toString());
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(
                    Map.of("login", user.login, "password", TestUsers.PASSWORD)))).andExpect(status().isOk());
            user.perform(transferFrom(user), Map.of("title", "t", "amount", 1, "currency", "PLN", "toAccountId", stranger.id))
                    .andExpect(status().isCreated());
            user.perform(post("/api/reservations/{a}/{h}", user.id, houseId), dates).andExpect(status().isCreated());
            for (String url : List.of("/api/accounts/me", "/api/accounts/" + user.login, "/api/transfers", "/api/reservations", "/api/houses")) {
                user.perform(get(url)).andExpect(status().isOk());
            }
            for (String url : List.of("/api/accounts", "/api/images", "/api/xml", "/api/reservations", "/api/accounts/xlsx")) {
                admin.perform(get(url)).andExpect(status().isOk());
            }

            assertTrue(statistics.getEntityLoadCount() > 0, "statistics are not working");
            assertEquals(0, statistics.getEntityStatistics(Image.class.getName()).getLoadCount());
            assertEquals(0, statistics.getEntityStatistics(Xml.class.getName()).getLoadCount());

            user.perform(get("/api/images/download/{id}", imageId(user))).andExpect(status().isOk());
            assertEquals(1, statistics.getEntityStatistics(Image.class.getName()).getLoadCount());
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test
    void imageIsReplacedInPlace() throws Exception {
        byte[] second = TestFiles.image("jpeg", 4, 4);
        upload(user, TestFiles.png(2, 2)).andExpect(status().isOk());
        long id = imageId(user);

        upload(user, second).andExpect(status().isOk());

        assertEquals(id, imageId(user));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM image WHERE account_id = ?", Integer.class, user.id));
        user.perform(get("/api/images/download/{id}", id)).andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(second));
    }

    @Test
    void largeImageComesBackUnchanged() throws Exception {
        BufferedImage noise = new BufferedImage(1150, 1150, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(1);
        for (int x = 0; x < 1150; x++) {
            for (int y = 0; y < 1150; y++) {
                noise.setRGB(x, y, random.nextInt());
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(noise, "png", output);
        assertTrue(output.size() > 3_500_000 && output.size() <= UploadedFiles.MAX_SIZE, "size " + output.size());

        upload(user, output.toByteArray()).andExpect(status().isOk());

        user.perform(get("/api/images/download/{id}", imageId(user))).andExpect(content().bytes(output.toByteArray()));
    }

    @Test
    void ownerDeletesImageAndCanAddAnother() throws Exception {
        upload(user, TestFiles.png(2, 2)).andExpect(status().isOk());
        long id = imageId(user);

        stranger.perform(delete("/api/images/{id}", id)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/images/{id}", id)).andExpect(status().isUnauthorized());
        assertEquals(id, imageId(user));

        user.perform(delete("/api/images/{id}", id)).andExpect(status().isNoContent());
        assertTrue(me(user).get("imageId").isNull());
        admin.perform(get("/api/images/download/{id}", id)).andExpect(status().isNotFound());
        admin.perform(delete("/api/images/{id}", id)).andExpect(status().isNotFound());
        user.perform(get("/api/accounts/profile/{id}", user.id)).andExpect(status().isOk());

        upload(user, TestFiles.png(3, 3)).andExpect(status().isOk());
        assertFalse(me(user).get("imageId").isNull());
    }

    @Test
    void listsShowImagesWithoutContent() throws Exception {
        upload(user, TestFiles.png(2, 2)).andExpect(status().isOk());
        int id = (int) imageId(user);

        admin.perform(get("/api/images")).andExpect(jsonPath("$[?(@.id == " + id + ")].accountId").value(user.id.intValue()))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].imageName").value("a.png"))
                .andExpect(jsonPath("$[0].imageByte").doesNotExist());
        admin.perform(get("/api/accounts")).andExpect(jsonPath("$[?(@.id == " + user.id + ")].imageId").value(id));
    }

    /** Such data could be created before a new upload started to replace the old image. */
    @Test
    void severalImagesOrImageWithoutOwnerDoNotBreakAccounts() throws Exception {
        jdbc.update("INSERT INTO image (image_name) VALUES ('nobody.png')");
        for (int i = 1; i <= 2; i++) {
            jdbc.update("INSERT INTO image (account_id, image_name, image_data) VALUES (?, ?, ?)", user.id, i + ".png", TestFiles.png(i, i));
        }

        long id = imageId(user);

        user.perform(get("/api/images/download/{id}", id)).andExpect(content().bytes(TestFiles.png(2, 2)));
        admin.perform(get("/api/accounts")).andExpect(jsonPath("$[?(@.id == " + user.id + ")].imageId").value((int) id));
        admin.perform(get("/api/images")).andExpect(status().isOk());
    }

    @Test
    void fileNotMigratedYetGivesNotFoundAndCanBeReplaced() throws Exception {
        jdbc.update("INSERT INTO image (account_id, image_name) VALUES (?, 'old.png')", user.id);
        jdbc.update("INSERT INTO xml (xml_name) VALUES ('old.xml')");
        Long xmlId = jdbc.queryForObject("SELECT MAX(id) FROM xml", Long.class);

        user.perform(get("/api/images/download/{id}", imageId(user))).andExpect(status().isNotFound());
        user.perform(get("/api/accounts/profile/{id}", user.id)).andExpect(status().isOk());
        admin.perform(get("/api/xml/download/{id}", xmlId)).andExpect(status().isNotFound());
        admin.perform(get("/api/xml/json/{id}", xmlId)).andExpect(status().isNotFound());

        upload(user, TestFiles.png(2, 2)).andExpect(status().isOk());
        user.perform(get("/api/images/download/{id}", imageId(user))).andExpect(status().isOk());
    }

    @Test
    void xmlIsStoredListedConvertedAndDeleted() throws Exception {
        String xml = "<order><item>Zażółć</item></order>";
        uploadXml(xml).andExpect(status().isOk());
        Integer id = jdbc.queryForObject("SELECT MAX(id) FROM xml", Integer.class);

        admin.perform(get("/api/xml")).andExpect(jsonPath("$[*].id", hasItem(id))).andExpect(jsonPath("$[0].xmlByte").doesNotExist());
        admin.perform(get("/api/xml/download/{id}", id)).andExpect(content().bytes(xml.getBytes(StandardCharsets.UTF_8)));
        assertEquals("Zażółć", objectMapper.readTree(admin.perform(get("/api/xml/json/{id}", id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).get("item").asText());

        user.perform(delete("/api/xml/{id}", id)).andExpect(status().isForbidden());
        admin.perform(delete("/api/xml/{id}", id)).andExpect(status().isNoContent());
        admin.perform(delete("/api/xml/{id}", id)).andExpect(status().isNotFound());
        admin.perform(get("/api/xml/download/{id}", id)).andExpect(status().isNotFound());
        admin.perform(get("/api/xml")).andExpect(jsonPath("$[*].id", not(hasItem(id))));
    }

    private ResultActions upload(TestUser owner, byte[] content) throws Exception {
        return owner.perform(multipart("/api/images/upload/{id}", owner.id)
                .file(new MockMultipartFile("image", "a.png", "image/png", content)));
    }

    private ResultActions uploadXml(String xml) throws Exception {
        return admin.perform(multipart("/api/xml/upload")
                .file(new MockMultipartFile("xml", "a.xml", "text/xml", xml.getBytes(StandardCharsets.UTF_8))));
    }

    private JsonNode me(TestUser owner) throws Exception {
        return objectMapper.readTree(owner.perform(get("/api/accounts/me")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private long imageId(TestUser owner) throws Exception {
        return me(owner).get("imageId").asLong();
    }
}
