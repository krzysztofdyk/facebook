package facebook.files;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class InvalidFileException extends ResponseStatusException {

    public InvalidFileException(HttpStatus status, String message) {
        super(status, message);
    }
}
