package facebook.postgres;

import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.PostgresTestDatabase;
import facebook.support.TestFiles;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Map;

import static facebook.support.TestUsers.transferFrom;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Behaviour that H2 cannot show. If the PostgreSQL switch ever failed, this would still run on H2 only. */
@H2IntegrationTest
@EnabledIfSystemProperty(named = "test.database", matches = "postgres")
class PostgresApplicationTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DataSource dataSource;

    @Test
    void applicationUsesTheTestDatabase() {
        PostgresTestDatabase.requireTestDatabase(dataSource);
        assertEquals("facebook_test facebook_test",
                jdbc.queryForObject("SELECT current_database() || ' ' || current_user", String.class));
    }

    @Test
    void transferGivesUpWhenAccountStaysLocked() throws Exception {
        TestUser sender = users.create(AccountRole.Technican);
        TestUser receiver = users.create(AccountRole.Technican);
        try (Connection other = PostgresTestDatabase.connect("public"); Statement statement = other.createStatement()) {
            other.setAutoCommit(false);
            statement.execute("SELECT 1 FROM account WHERE id = " + sender.id + " FOR UPDATE");

            sender.perform(transferFrom(sender), Map.of("title", "t", "amount", 10, "currency", "PLN", "toAccountId", receiver.id))
                    .andExpect(status().isConflict());

            other.rollback();
        }
        assertEquals(10_000L, users.reload(sender).getBalance());
        assertEquals(10_000L, users.reload(receiver).getBalance());
    }

    @Test
    void userWithImageCanStillUseTheApplication() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        upload(user);

        user.perform(get("/api/accounts/me")).andExpect(status().isOk());
    }

    @Test
    void userWithImageCanStillLogIn() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        upload(user);

        mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"" + user.login + "\",\"password\":\"" + TestUsers.PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void replacedImageLeavesNoUnusedData() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        TestUser admin = users.create(AccountRole.Admin);
        upload(user);
        long before = largeObjects();

        admin.perform(multipart("/api/images/upload/{id}", user.id)
                .file(new MockMultipartFile("image", "b.png", "image/png", TestFiles.png(3, 3)))).andExpect(status().isOk());

        assertEquals(before, largeObjects());
    }

    private static void upload(TestUser user) throws Exception {
        user.perform(multipart("/api/images/upload/{id}", user.id)
                .file(new MockMultipartFile("image", "a.png", "image/png", TestFiles.png(2, 2)))).andExpect(status().isOk());
    }

    private long largeObjects() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM pg_largeobject_metadata", Long.class);
    }
}
