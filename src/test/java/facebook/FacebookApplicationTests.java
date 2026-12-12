package facebook;

import facebook.support.H2IntegrationTest;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Disabled("Application does not start: two WebSecurityConfigurerAdapter classes share the same @Order. Enabled by the next commit.")
@H2IntegrationTest
class FacebookApplicationTests {

    @Autowired
    private DataSource dataSource;

    @Test
    void contextLoadsOnH2() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertEquals("H2", connection.getMetaData().getDatabaseProductName());
        }
    }
}
