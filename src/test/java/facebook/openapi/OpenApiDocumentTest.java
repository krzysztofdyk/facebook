package facebook.openapi;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import facebook.account.AccountDto;
import facebook.account.AccountDtoResponse;
import facebook.account.AccountSummary;
import facebook.admin.MoneyDto;
import facebook.balance.BalanceOperationDtoResponse;
import facebook.enums.AccountRole;
import facebook.exeptions.ApiError;
import facebook.house.HouseDto;
import facebook.house.HouseDtoResponse;
import facebook.image.ImageDtoResponse;
import facebook.jwt.JwtRequest;
import facebook.jwt.JwtResponse;
import facebook.jwt.PasswordChangeRequest;
import facebook.reservation.ReservationDto;
import facebook.reservation.ReservationDtoResponse;
import facebook.reservation.ReservedDates;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import facebook.transfer.CurrencySummary;
import facebook.transfer.TransferDtoRequest;
import facebook.transfer.TransferDtoResponse;
import facebook.transfer.TransferTitleRequest;
import facebook.xml.XmlDtoResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The documentation must be complete, agree with the real API and open nothing but itself. */
@H2IntegrationTest
@TestPropertySource(properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true"})
class OpenApiDocumentTest {

    private static final Set<String> PUBLIC = Set.of("POST /authenticate", "POST /api/accounts");
    private static final List<Class<?>> MODELS = List.of(JwtRequest.class, JwtResponse.class, PasswordChangeRequest.class,
            AccountDto.class, AccountDtoResponse.class, AccountSummary.class, MoneyDto.class, BalanceOperationDtoResponse.class,
            TransferDtoRequest.class, TransferTitleRequest.class, TransferDtoResponse.class, CurrencySummary.class,
            HouseDto.class, HouseDtoResponse.class, ReservationDto.class, ReservationDtoResponse.class, ReservedDates.class,
            ImageDtoResponse.class, XmlDtoResponse.class, ApiError.class);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private Environment environment;
    @Autowired
    private TestUsers users;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;

    private String text;
    private JsonNode document;
    private final Map<String, JsonNode> operations = new TreeMap<>();

    @BeforeEach
    void readDocument() throws Exception {
        text = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        document = objectMapper.readTree(text);
        document.get("paths").fields().forEachRemaining(path -> path.getValue().fields().forEachRemaining(
                method -> operations.put(method.getKey().toUpperCase() + " " + path.getKey(), method.getValue())));
    }

    @Test
    void everyEndpointIsDocumentedAndNothingElse() {
        Set<String> real = new TreeSet<>();
        mapping.getHandlerMethods().forEach((info, handler) -> {
            if (handler.getBeanType().getName().startsWith("facebook.")) {
                info.getMethodsCondition().getMethods().forEach(method ->
                        info.getPatternValues().forEach(path -> real.add(method + " " + path)));
            }
        });
        assertEquals(real, operations.keySet());
    }

    @Test
    void everyOperationIsDescribed() {
        Set<String> ids = new TreeSet<>();
        operations.forEach((name, operation) -> {
            assertFalse(operation.path("summary").asText().isBlank(), name);
            assertTrue(operation.path("description").asText().startsWith("**Access:** "), name);
            assertTrue(ids.add(operation.get("operationId").asText()), "repeated operationId: " + name);
            assertFalse(operation.get("operationId").asText().contains("_"), name);
            operation.path("parameters").forEach(parameter ->
                    assertFalse(parameter.path("description").asText().isBlank(), name + " " + parameter));

            JsonNode responses = operation.get("responses");
            Set<String> codes = names(responses);
            assertEquals(1, codes.stream().filter(code -> code.startsWith("2")).count(), name + codes);
            assertTrue(codes.contains("500"), name);
            codes.stream().filter(code -> code.startsWith("4") || code.startsWith("5")).forEach(code -> {
                JsonNode json = responses.get(code).at("/content/application~1json");
                assertEquals("#/components/schemas/ApiError", json.at("/schema/$ref").asText(), name + code);
                assertFalse(json.get("examples").isEmpty(), name + code);
                json.get("examples").forEach(example -> {
                    assertEquals(code, example.at("/value/status").asText(), name);
                    assertEquals(name.substring(name.indexOf(' ') + 1), example.at("/value/path").asText());
                });
            });
            assertEquals(name.contains(" /transfers"), operation.path("deprecated").asBoolean(), name);
        });
    }

    /** Without a token every operation that the document calls protected really answers 401. */
    @Test
    void documentedAccessIsTheRealOne() throws Exception {
        for (Map.Entry<String, JsonNode> each : operations.entrySet()) {
            String[] name = each.getKey().split(" ");
            boolean isPublic = each.getValue().has("security") && each.getValue().get("security").isEmpty();
            assertEquals(PUBLIC.contains(each.getKey()), isPublic, each.getKey());
            assertEquals(!isPublic, each.getValue().get("responses").has("401") && !isPublic, each.getKey());
            if (!isPublic) {
                String url = name[1].replace("{status}", "Active").replaceAll("\\{\\w+}", "1");
                mockMvc.perform(request(HttpMethod.resolve(name[0]), url)).andExpect(status().isUnauthorized());
            }
        }
        assertEquals("bearer", document.at("/components/securitySchemes/bearerAuth/scheme").asText());
        assertEquals("JWT", document.at("/components/securitySchemes/bearerAuth/bearerFormat").asText());
        assertTrue(document.at("/security/0").has("bearerAuth"));
        assertTrue(access("GET /api/accounts").startsWith("**Access:** ADMIN."));
        assertTrue(access("GET /api/houses").startsWith("**Access:** every logged-in user."));
        assertTrue(access("POST /api/transfers/{senderId}").startsWith("**Access:** only the owner of the account, not even an ADMIN."));
    }

    /** Field names are compared with what Jackson really reads and writes. */
    @Test
    void modelsHaveExactlyTheRealFields() {
        JsonNode schemas = document.at("/components/schemas");
        assertEquals(MODELS.stream().map(Class::getSimpleName).collect(Collectors.toCollection(TreeSet::new)), names(schemas));
        for (Class<?> model : MODELS) {
            JsonNode schema = schemas.get(model.getSimpleName());
            assertEquals(fieldsOf(model), names(schema.get("properties")), model.getSimpleName());
            schema.get("properties").fields().forEachRemaining(field -> assertTrue(
                    Stream.of("description", "example", "enum", "$ref").anyMatch(field.getValue()::has),
                    model.getSimpleName() + "." + field.getKey()));
        }
    }

    @Test
    void requiredOptionalAndFormattedFieldsAreMarked() {
        assertEquals(Set.of("name", "unitPrice"), required("HouseDto"));
        assertEquals(Set.of("amount", "currency", "toAccountId"), required("TransferDtoRequest"));
        assertEquals(Set.of("firstName", "lastName"), required("AccountDto"));
        assertEquals(Set.of("timestamp", "status", "error", "message", "path"), required("ApiError"));
        assertEquals(fieldsOf(TransferDtoResponse.class), required("TransferDtoResponse"));
        assertEquals("integer", property("HouseDto", "unitPrice").get("type").asText());
        assertEquals("date", property("ReservationDto", "startDate").get("format").asText());
        assertEquals("date-time", property("TransferDtoResponse", "createdAt").get("format").asText());
        assertEquals("string", property("TransferDtoResponse", "localTime").get("type").asText());
        assertEquals("number", property("AccountDtoResponse", "balance").get("type").asText());
        assertTrue(property("TransferDtoResponse", "createdAt").get("nullable").asBoolean());
        assertEquals(8, property("AccountDto", "password").get("minLength").asInt());
        JsonNode key = operations.get("POST /api/transfers/{senderId}").at("/parameters/1");
        assertEquals("Idempotency-Key", key.get("name").asText());
        assertTrue(key.get("required").asBoolean());
        for (String upload : List.of("POST /api/images/upload/{accountId}", "POST /api/xml/upload")) {
            assertEquals(Set.of("multipart/form-data"), names(operations.get(upload).at("/requestBody/content")));
        }
    }

    @Test
    void documentHasNoConfigurationOrInternalNames() {
        for (String property : List.of("jwt.secret", "spring.datasource.url", "spring.mail.username", "files.dir")) {
            assertFalse(text.contains(environment.getRequiredProperty(property)), property);
        }
        for (String internal : List.of("jdbc:", "AccountPrincipal", "forbiddenFields", "performedByAccountId", "requestHash", "$2a$")) {
            assertFalse(text.contains(internal), internal);
        }
    }

    /** Both formats come from one cached document, so reading one must not spoil the other. */
    @Test
    void yamlAndJsonCanBothBeRead() throws Exception {
        String yaml = mockMvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(yaml.contains("/api/transfers/{senderId}"));
        assertEquals(text, mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString());
    }

    @Test
    void onlyReadingOfDocumentationIsOpened() throws Exception {
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mockMvc.perform(post("/v3/api-docs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/houses")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/other")).andExpect(status().isUnauthorized());
        assertThrows(RequestRejectedException.class, () -> mockMvc.perform(get("/v3/api-docs/../../api/houses")));
        TestUser user = users.create(AccountRole.Technican);
        user.perform(get("/api/accounts")).andExpect(status().isForbidden());
        user.perform(get("/api/accounts/me")).andExpect(status().isOk());
    }

    /** The example of registration from the document is accepted by the real endpoint, and so is the returned token. */
    @Test
    void examplesFromTheDocumentWork() throws Exception {
        String login = "doc-" + System.nanoTime();
        Map<String, Object> body = new TreeMap<>();
        document.at("/components/schemas/AccountDto/properties").fields().forEachRemaining(
                field -> body.put(field.getKey(), field.getValue().get("example").asText()));
        body.put("login", login);
        body.put("email", login + "@example.com");
        mockMvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk());
        String answer = mockMvc.perform(post("/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("login", login, "password", body.get("password")))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mockMvc.perform(get("/api/accounts/me").header("Authorization", "Bearer " + objectMapper.readTree(answer).get("token").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void unknownAccessRuleIsNotGuessed() {
        assertThrows(IllegalStateException.class, () -> OpenApiConfiguration.describe("hasRole('ADMIN') or @access.isFriend(#id)"));
    }

    private Set<String> fieldsOf(Class<?> model) {
        JavaType type = objectMapper.constructType(model);
        boolean response = model.getSimpleName().endsWith("Response")
                || Set.of(AccountSummary.class, ReservedDates.class, CurrencySummary.class, ApiError.class).contains(model);
        return (response
                ? objectMapper.getSerializationConfig().introspect(type).findProperties().stream()
                : objectMapper.getDeserializationConfig().introspect(type).findProperties().stream()
                .filter(BeanPropertyDefinition::couldDeserialize).filter(property -> !property.getName().equals("forbiddenFields")))
                .map(BeanPropertyDefinition::getName).collect(Collectors.toCollection(TreeSet::new));
    }

    private Set<String> required(String model) {
        Set<String> names = new TreeSet<>();
        document.at("/components/schemas/" + model + "/required").forEach(name -> names.add(name.asText()));
        return names;
    }

    private JsonNode property(String model, String field) {
        return document.at("/components/schemas/" + model + "/properties/" + field);
    }

    private String access(String operation) {
        return operations.get(operation).get("description").asText();
    }

    private static Set<String> names(JsonNode node) {
        Set<String> names = new TreeSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
