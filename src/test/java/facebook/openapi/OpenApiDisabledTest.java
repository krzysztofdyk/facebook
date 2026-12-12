package facebook.openapi;

import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Without SWAGGER_ENABLED=true there is no documentation, not even for a logged-in user. */
@H2IntegrationTest
class OpenApiDisabledTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TestUsers users;
    @Autowired
    private ApplicationContext context;

    @ParameterizedTest
    @ValueSource(strings = {"/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/swagger-config", "/swagger-ui.html", "/swagger-ui/index.html"})
    void documentationIsOffByDefault(String url) throws Exception {
        mockMvc.perform(get(url)).andExpect(status().isUnauthorized());
        users.create(AccountRole.Technican).perform(get(url)).andExpect(status().isNotFound());
    }

    @Test
    void securityIsTheSameAsWithoutTheDocumentation() {
        assertEquals(0, context.getBeanNamesForType(OpenApiConfiguration.class).length);
    }
}
