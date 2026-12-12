package facebook.exeptions;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/** Answered with 400, with a message for every wrong field. */
@Getter
public class InvalidFieldsException extends ResponseStatusException {

    private final transient Map<String, String> errors;

    InvalidFieldsException(Map<String, String> errors) {
        super(HttpStatus.BAD_REQUEST, String.join(" ", errors.values()));
        this.errors = errors;
    }
}
