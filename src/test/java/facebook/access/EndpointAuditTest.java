package facebook.access;

import facebook.support.H2IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Lists every endpoint with its access rule. A new or changed endpoint fails this test until its
 * rule is written down here.
 */
@H2IntegrationTest
class EndpointAuditTest {

    private static final String ADMIN = "hasRole('ADMIN')";
    private static final String OWN_ACCOUNT = ADMIN + " or @access.isOwnAccount(#accountId)";
    private static final String OWN_RESERVATION = ADMIN + " or @access.isOwnReservation(#reservationId)";
    private static final String PUBLIC = "public";
    private static final String LOGGED_IN = "any logged-in user, no private data of others";

    private static final Map<String, String> RULES = new TreeMap<>(Map.ofEntries(
            Map.entry("POST /authenticate", PUBLIC),
            Map.entry("POST /api/accounts", PUBLIC),
            Map.entry("GET /api/accounts", ADMIN),
            Map.entry("GET /api/accounts/me", LOGGED_IN),
            Map.entry("PUT /api/accounts/me/password", LOGGED_IN), // always the account from the token
            Map.entry("GET /api/accounts/lookup", LOGGED_IN), // AccountSummary only
            Map.entry("GET /api/accounts/id/{accountId}", OWN_ACCOUNT),
            Map.entry("GET /api/accounts/{accountId}/balance-operations", OWN_ACCOUNT),
            Map.entry("PUT /api/accounts/admin/{accountId}/status/{status}", ADMIN),
            Map.entry("GET /api/accounts/{accountLogin}", ADMIN + " or @access.isOwnLogin(#accountLogin)"),
            Map.entry("PUT /api/accounts/{accountId}", OWN_ACCOUNT),
            Map.entry("DELETE /api/accounts/{accountId}", OWN_ACCOUNT),
            Map.entry("PUT /api/accounts/admin/{accountId}/role", ADMIN),
            Map.entry("PUT /api/accounts/admin/{accountId}/status", ADMIN),
            Map.entry("PUT /api/accounts/admin/{accountId}/balance", ADMIN),
            Map.entry("GET /api/accounts/xlsx", ADMIN),
            Map.entry("GET /api/accounts/transfers-history/{transferId}", ADMIN + " or @access.isTransferParty(#transferId)"),
            Map.entry("GET /api/accounts/accounts-history/{accountId}", OWN_ACCOUNT),
            Map.entry("GET /api/accounts/profile/{accountId}", OWN_ACCOUNT),
            Map.entry("GET /api/houses", LOGGED_IN),
            Map.entry("GET /api/houses/{houseId}", LOGGED_IN),
            Map.entry("GET /api/houses/{houseId}/reserved-dates", LOGGED_IN), // dates only
            Map.entry("POST /api/houses", ADMIN),
            Map.entry("PUT /api/houses/{houseId}", ADMIN),
            Map.entry("DELETE /api/houses/{houseId}", ADMIN),
            Map.entry("GET /api/reservations", LOGGED_IN), // filtered to own reservations
            Map.entry("POST /api/reservations/{accountId}/{houseId}", OWN_ACCOUNT),
            Map.entry("GET /api/reservations/{reservationId}", OWN_RESERVATION),
            Map.entry("PUT /api/reservations/{reservationId}", OWN_RESERVATION),
            Map.entry("DELETE /api/reservations/{reservationId}", OWN_RESERVATION),
            Map.entry("GET /api/images", ADMIN),
            Map.entry("POST /api/images/upload/{accountId}", OWN_ACCOUNT),
            Map.entry("GET /api/images/download/{imageId}", ADMIN + " or @access.isOwnImage(#imageId)"),
            Map.entry("DELETE /api/images/{imageId}", ADMIN + " or @access.isOwnImage(#imageId)"),
            Map.entry("GET /api/xml", ADMIN),
            Map.entry("DELETE /api/xml/{xmlId}", ADMIN),
            Map.entry("POST /api/xml/upload", ADMIN),
            Map.entry("GET /api/xml/download/{xmlId}", ADMIN),
            Map.entry("GET /api/xml/json/{xmlId}", ADMIN),
            // the lists and statistics below cover only transfers visible to the user
            Map.entry("GET /api/transfers", LOGGED_IN),
            Map.entry("GET /api/transfers/{transferId}", ADMIN + " or @access.isTransferParty(#transferId)"),
            Map.entry("POST /api/transfers/{senderId}", "@access.isOwnAccount(#senderId)"),
            Map.entry("PUT /api/transfers/{transferId}", "@access.isTransferSender(#transferId)"),
            Map.entry("GET /api/transfers/summary", LOGGED_IN),
            Map.entry("GET /api/transfers/statistics", LOGGED_IN),
            Map.entry("GET /api/transfers/statistics/{currencyName}", LOGGED_IN),
            Map.entry("GET /api/transfers/currency", LOGGED_IN)
    ));

    static {
        // The old address of transfers has the same rules.
        new TreeMap<>(RULES).forEach((endpoint, rule) -> {
            if (endpoint.contains("/api/transfers")) {
                RULES.put(endpoint.replace("/api/transfers", "/transfers"), rule);
            }
        });
    }

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapping;

    @Test
    void everyEndpointHasDeclaredRule() {
        Map<String, String> actual = new TreeMap<>();
        mapping.getHandlerMethods().forEach((info, handler) -> {
            if (handler.getBeanType().getName().startsWith("facebook.")) {
                info.getMethodsCondition().getMethods().forEach(method -> info.getPatternValues().forEach(path -> {
                    String endpoint = method + " " + path;
                    actual.put(endpoint, ruleOf(handler, RULES.get(endpoint)));
                }));
            }
        });

        assertEquals(RULES, actual);
    }

    private static String ruleOf(HandlerMethod handler, String declared) {
        PreAuthorize rule = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PreAuthorize.class);
        if (rule == null) {
            rule = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), PreAuthorize.class);
        }
        if (rule != null) {
            return rule.value();
        }
        boolean needsNoAnnotation = PUBLIC.equals(declared) || LOGGED_IN.equals(declared);
        return needsNoAnnotation ? declared : "no rule";
    }
}
