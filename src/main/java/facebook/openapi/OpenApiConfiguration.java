package facebook.openapi;

import facebook.exeptions.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.SpringDocUtils;
import org.springdoc.core.customizers.OpenApiCustomiser;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Description of the API at /v3/api-docs and Swagger UI at /swagger-ui.html. Exists only with
 * SWAGGER_ENABLED=true. Access rules are read from @PreAuthorize, so they cannot differ from the
 * real ones; texts and possible errors come from annotations of the controllers.
 */
@Configuration
@ConditionalOnProperty("springdoc.api-docs.enabled")
public class OpenApiConfiguration {

    private static final String OLD_TRANSFERS = "/transfers";
    private static final String OLD_TRANSFERS_TAG = "Transfers (old address)";
    private static final String[] DOCUMENTATION = {"/v3/api-docs*", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"};
    private static final String BEARER = "bearerAuth";
    private static final String JSON = org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

    private static final String DESCRIPTION = "### How to log in here\n"
            + "1. Run `POST /authenticate` with your login and password.\n"
            + "2. Copy `token` from the response.\n"
            + "3. Click **Authorize**, paste the token without the word Bearer, and confirm.\n\n"
            + "The token works until `expiresAt` (5 hours). To log out, the client forgets it.\n\n"
            + "**Requests sent from this page are real**: they change data in the connected database.\n\n"
            + "### Access\n"
            + "Every operation starts with its access rule. **USER** is an account with the role Technican or HR, "
            + "**ADMIN** one with the role Admin. A USER who asks for an item that belongs to someone else or does not "
            + "exist gets 403 in both cases, so only an ADMIN sees 404.\n\n"
            + "### Formats\n"
            + "* Date: `2026-12-31`. Date with time: UTC, `2026-12-31T14:30:00Z`.\n"
            + "* Money: a decimal number in the currency of the account, for example `10.50`. The price of a house is a whole number.\n\n"
            + "### Errors\n"
            + "Every error has the form `ApiError`. Show `message` to the user; when `errors` is present, it holds a message "
            + "for each wrong field. Any address called with a wrong method gives 405.";

    private static final Map<String, String> PARAMETERS = Map.ofEntries(
            Map.entry("accountId", "Id of the account"),
            Map.entry("senderId", "Id of your own account"),
            Map.entry("accountLogin", "Login of the account"),
            Map.entry("login", "Exact login, letter case matters"),
            Map.entry("isActive", "true: only active accounts, false: only inactive, missing: all"),
            Map.entry("status", "Status to set"),
            Map.entry("transferId", "Id of the transfer"),
            Map.entry("currencyName", "ISO 4217 code, for example PLN"),
            Map.entry("Idempotency-Key", "New unique key of every transfer, best a UUID: 8 to 100 letters, digits, '-' or '_'. "
                    + "Repeat it only to retry the same request."),
            Map.entry("houseId", "Id of the house"),
            Map.entry("reservationId", "Id of the reservation"),
            Map.entry("imageId", "Id of the image, imageId of the account"),
            Map.entry("xmlId", "Id of the XML file"));

    /** Objects in responses always have all their fields; those that may be empty are marked as nullable. */
    private static final Set<String> OTHER_RESPONSES = Set.of("AccountSummary", "ReservedDates", "CurrencySummary");

    static {
        SpringDocUtils.getConfig().addAnnotationsToIgnore(AuthenticationPrincipal.class);
    }

    /** Opens only reading of the documentation. All other addresses stay with SecurityConfiguration. */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public SecurityFilterChain documentationFilterChain(HttpSecurity http) throws Exception {
        http.requestMatchers().antMatchers(HttpMethod.GET, DOCUMENTATION)
                .and()
                .authorizeRequests().anyRequest().permitAll()
                .and()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS);
        return http.build();
    }

    @Bean
    public OpenAPI openApi() {
        Components components = new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                .description("The token field of the response of POST /authenticate."));
        return new OpenAPI()
                .info(new Info().title("Facebook API").version("1").description(DESCRIPTION))
                .tags(List.of(
                        new Tag().name("Login").description("Getting a token"),
                        new Tag().name("Accounts").description("Registration, profile, password and balance history"),
                        new Tag().name("Administration").description("Roles, statuses and balances of accounts"),
                        new Tag().name("Transfers").description("Sending money and the history of transfers"),
                        new Tag().name("Houses").description("Houses to reserve and the dates when they are taken"),
                        new Tag().name("Reservations").description("Stays in houses"),
                        new Tag().name("Images").description("Profile photos"),
                        new Tag().name("Reports").description("Word and Excel files to download"),
                        new Tag().name("XML files").description("Storing XML files and reading them as JSON"),
                        new Tag().name(OLD_TRANSFERS_TAG).description("Same operations as Transfers, kept for older clients")))
                .components(components)
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    @Bean
    public OperationCustomizer describeOperation() {
        return (operation, handler) -> {
            PreAuthorize rule = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
            if (rule == null) {
                rule = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
            }
            boolean isPublic = handler.hasMethodAnnotation(SecurityRequirements.class);
            String access = isPublic ? "everyone, without a token" : rule == null ? "every logged-in user" : describe(rule.value());
            String details = operation.getDescription() == null ? "" : "\n\n" + operation.getDescription();
            operation.setDescription("**Access:** " + access + "." + details);

            describeParameters(operation);
            describeUpload(operation, handler);
            if (handler.getMethod().getName().equals("updateAccount")) {
                operation.getRequestBody().getContent().values().forEach(media -> media.setExample(
                        Map.of("firstName", "Anna", "lastName", "Nowak", "city", "Gdynia")));
            }
            addErrors(operation, handler, isPublic, rule != null);
            return operation;
        };
    }

    @Bean
    public OpenApiCustomiser finishDocument() {
        return openApi -> {
            // Added here and not in openApi(), because springdoc copies that object through JSON and fails on this schema.
            ModelConverters.getInstance().read(ApiError.class).forEach(openApi.getComponents()::addSchemas);
            openApi.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
                if (path.startsWith(OLD_TRANSFERS)) {
                    operation.setDeprecated(true);
                    operation.setTags(List.of(OLD_TRANSFERS_TAG));
                    operation.setOperationId(operation.getOperationId().replaceAll("_\\d+$", "") + "OldAddress");
                } else {
                    operation.setOperationId(operation.getOperationId().replaceAll("_\\d+$", ""));
                }
                // The same error example is shared by both addresses, so the path is set on copies.
                operation.getResponses().values().forEach(response -> setPath(response, path));
            }));
            openApi.getComponents().getSchemas().forEach((name, schema) -> {
                if (name.endsWith("Response") || OTHER_RESPONSES.contains(name)) {
                    schema.setRequired(new ArrayList<>(properties(schema).keySet()));
                }
            });
        };
    }

    /** Fails for a rule it does not know, so a new kind of rule cannot be documented wrongly. */
    static String describe(String rule) {
        boolean admin = rule.startsWith("hasRole('ADMIN')");
        String owner = rule.replace("hasRole('ADMIN')", "").replace(" or ", "").replaceAll("\\(#\\w+\\)", "");
        switch (owner) {
            case "":
                return "ADMIN";
            case "@access.isOwnAccount":
            case "@access.isOwnLogin":
                return admin ? "ADMIN, or the owner of the account" : "only the owner of the account, not even an ADMIN";
            case "@access.isTransferParty":
                return "ADMIN, or the sender or receiver of the transfer";
            case "@access.isTransferSender":
                return "only the sender of the transfer, not even an ADMIN";
            case "@access.isOwnReservation":
                return "ADMIN, or the owner of the reservation";
            case "@access.isOwnImage":
                return "ADMIN, or the owner of the image";
            default:
                throw new IllegalStateException("Describe this access rule: " + rule);
        }
    }

    private static void describeParameters(Operation operation) {
        if (operation.getParameters() == null) {
            return;
        }
        for (Parameter parameter : operation.getParameters()) {
            parameter.setDescription(PARAMETERS.get(parameter.getName()));
            if (parameter.getName().equals("Idempotency-Key")) {
                // Optional only in Java, so that the answer can be a readable 400.
                parameter.setRequired(true);
                parameter.setExample("3f0c9a52-6f0e-4b61-9a55-0d7a3c1e8b24");
            }
        }
    }

    /** Files are sent as a form; without "consumes" in the controller springdoc would describe them as JSON. */
    private static void describeUpload(Operation operation, HandlerMethod handler) {
        boolean upload = Arrays.stream(handler.getMethod().getParameterTypes()).anyMatch(MultipartFile.class::equals);
        if (upload) {
            MediaType form = operation.getRequestBody().getContent().values().iterator().next();
            operation.getRequestBody().required(true)
                    .setContent(new Content().addMediaType(org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE, form));
        }
    }

    private static void addErrors(Operation operation, HandlerMethod handler, boolean isPublic, boolean hasRule) {
        Map<Integer, Map<String, String>> errors = new TreeMap<>();
        for (ErrorResponse error : AnnotatedElementUtils.findMergedRepeatableAnnotations(handler.getMethod(), ErrorResponse.class)) {
            errors.computeIfAbsent(error.code(), code -> new LinkedHashMap<>()).put(error.message(), error.field());
        }
        boolean hasJsonBody = operation.getRequestBody() != null && operation.getRequestBody().getContent().containsKey(JSON);
        if (hasJsonBody) {
            add(errors, 400, "The request body is missing or has a wrong format.");
            add(errors, 415, "Content type 'text/plain;charset=UTF-8' not supported");
        }
        if (operation.getParameters() != null) {
            operation.getParameters().stream()
                    .filter(parameter -> !"string".equals(parameter.getSchema().getType()) || parameter.getSchema().getEnum() != null)
                    .forEach(parameter -> add(errors, 400, "Parameter '" + parameter.getName() + "' has a wrong value."));
        }
        if (!isPublic) {
            add(errors, 401, "You have to log in.");
        }
        if (hasRule) {
            add(errors, 403, "You are not allowed to do this.");
        }
        add(errors, 500, "Unexpected server error.");
        errors.forEach((code, messages) -> operation.getResponses().addApiResponse(code.toString(), errorResponse(code, messages)));
    }

    private static void add(Map<Integer, Map<String, String>> errors, int code, String message) {
        errors.computeIfAbsent(code, key -> new LinkedHashMap<>()).putIfAbsent(message, "");
    }

    private static ApiResponse errorResponse(int code, Map<String, String> messages) {
        MediaType media = new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiError"));
        messages.forEach((message, field) -> {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("timestamp", "2026-12-31T14:30:00Z");
            body.put("status", code);
            body.put("error", HttpStatus.valueOf(code).getReasonPhrase());
            body.put("message", message);
            body.put("path", "");
            if (!field.isEmpty()) {
                body.put("errors", Map.of(field, message));
            }
            media.addExamples(message, new Example().value(body));
        });
        return new ApiResponse().description(String.join(" / ", messages.keySet()))
                .content(new Content().addMediaType(JSON, media));
    }

    private static void setPath(ApiResponse response, String path) {
        if (response.getContent() == null) {
            return;
        }
        for (MediaType media : response.getContent().values()) {
            if (media.getExamples() != null) {
                media.getExamples().values().forEach(example -> {
                    if (example.getValue() instanceof Map) {
                        Map<Object, Object> body = new LinkedHashMap<>((Map<?, ?>) example.getValue());
                        body.put("path", path);
                        example.setValue(body);
                    }
                });
            }
        }
    }

    private static Map<?, ?> properties(Schema<?> schema) {
        return schema.getProperties() == null ? Map.of() : schema.getProperties();
    }
}
