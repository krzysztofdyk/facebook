package facebook.exeptions;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Value;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Map;

/** Body of every error response. ApiErrorAttributes gives the same fields to errors outside controllers. */
@Value
public class ApiError {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "UTC, for example 2026-12-31T14:30:00Z")
    Instant timestamp = Instant.now();
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "HTTP code", example = "400")
    int status;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Name of the HTTP code", example = "Bad Request")
    String error;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Readable explanation", example = "Email is not valid.")
    String message;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "/api/accounts")
    String path;
    /** Field name and what is wrong with it. Present only when particular fields are wrong. */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @Schema(description = "Message for each wrong field. Present only when particular fields are wrong", example = "{\"email\": \"Email is not valid.\"}")
    Map<String, String> errors;

    public ApiError(HttpStatus status, String message, String path, Map<String, String> errors) {
        this.status = status.value();
        this.error = status.getReasonPhrase();
        this.message = message == null ? defaultMessage(status) : message;
        this.path = path;
        this.errors = errors;
    }

    /** For server errors always this text, because their own could reveal internal details. */
    static String defaultMessage(HttpStatus status) {
        switch (status) {
            case UNAUTHORIZED:
                return "You have to log in.";
            case FORBIDDEN:
                return "You are not allowed to do this.";
            case NOT_FOUND:
                return "Not found.";
            case INTERNAL_SERVER_ERROR:
                return "Unexpected server error.";
            default:
                return status.getReasonPhrase() + ".";
        }
    }
}
