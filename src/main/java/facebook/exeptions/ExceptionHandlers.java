package facebook.exeptions;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import facebook.balance.InvalidMoneyException;
import facebook.jwt.TooManyLoginAttemptsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.Objects;

/**
 * Turns known errors into ApiError. Others are left alone on purpose: access errors belong to
 * Spring Security, and unexpected ones are logged by the server and answered by ApiErrorAttributes.
 */
@RestControllerAdvice
@Slf4j
public class ExceptionHandlers extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Object> handleStatus(ResponseStatusException exception, WebRequest request) {
        return answer(exception.getStatus(), exception.getReason(), exception.getResponseHeaders(), request);
    }

    @ExceptionHandler(InvalidFieldsException.class)
    public ResponseEntity<Object> handleInvalidFields(InvalidFieldsException exception, WebRequest request) {
        return answer(HttpStatus.BAD_REQUEST, exception.getReason(), exception.getErrors(), new HttpHeaders(), request);
    }

    @ExceptionHandler(TransferException.class)
    public ResponseEntity<Object> handleTransfer(TransferException exception, WebRequest request) {
        return answer(exception.httpStatus, exception.getMessage(), request);
    }

    @ExceptionHandler(InvalidMoneyException.class)
    public ResponseEntity<Object> handleMoney(InvalidMoneyException exception, WebRequest request) {
        return answer(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    /** Lock timeout or deadlock: the transaction was rolled back, so the request can be repeated. */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<Object> handleLockFailure(PessimisticLockingFailureException exception, WebRequest request) {
        log.warn("Operation rolled back because a row was locked: {}", exception.getClass().getSimpleName());
        return answer(HttpStatus.CONFLICT, "Someone else is changing this data, please try again.", request);
    }

    /** For example a login taken by a parallel request, or deleting a house that has reservations. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleConstraintViolation(DataIntegrityViolationException exception, WebRequest request) {
        log.warn("Operation rolled back by a database constraint: {}", exception.getClass().getSimpleName());
        return answer(HttpStatus.CONFLICT, "The change conflicts with existing data.", request);
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<Object> handleTooManyLogins(TooManyLoginAttemptsException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfterSeconds()));
        return answer(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage(), headers, request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Object> handleTooLargeFile(MaxUploadSizeExceededException exception, WebRequest request) {
        return answer(HttpStatus.PAYLOAD_TOO_LARGE, "The file is too large.", request);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Object> handleMultipart(MultipartException exception, WebRequest request) {
        return answer(HttpStatus.BAD_REQUEST, "The file has to be sent as multipart/form-data.", request);
    }

    /** Errors found by Spring MVC itself, such as a wrong method or a missing parameter. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body, HttpHeaders headers,
                                                             HttpStatus status, WebRequest request) {
        String message = exception.getMessage();
        Map<String, String> errors = Map.of();
        if (status.is5xxServerError()) {
            log.error("Request failed.", exception);
            message = null;
        } else if (exception instanceof HttpMessageNotReadableException) {
            message = "The request body is missing or has a wrong format.";
            errors = wrongField(exception.getCause());
        } else if (exception instanceof MethodArgumentTypeMismatchException) {
            message = "Parameter '" + ((MethodArgumentTypeMismatchException) exception).getName() + "' has a wrong value.";
        } else if (exception instanceof TypeMismatchException) {
            message = "A parameter has a wrong value.";
        }
        return answer(status, message, errors, headers, request);
    }

    /** A value of a wrong type, such as a text instead of a date. Its own message would reveal class names. */
    private static Map<String, String> wrongField(Throwable cause) {
        if (!(cause instanceof MismatchedInputException)) {
            return Map.of();
        }
        return ((MismatchedInputException) cause).getPath().stream()
                .map(JsonMappingException.Reference::getFieldName)
                .filter(Objects::nonNull)
                .findFirst()
                .map(field -> Map.of(field, "The value has a wrong format."))
                .orElse(Map.of());
    }

    private static ResponseEntity<Object> answer(HttpStatus status, String message, WebRequest request) {
        return answer(status, message, new HttpHeaders(), request);
    }

    private static ResponseEntity<Object> answer(HttpStatus status, String message, HttpHeaders headers, WebRequest request) {
        return answer(status, message, Map.of(), headers, request);
    }

    private static ResponseEntity<Object> answer(HttpStatus status, String message, Map<String, String> errors,
                                                 HttpHeaders headers, WebRequest request) {
        String path = ((ServletWebRequest) request).getRequest().getRequestURI();
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError(status, message, path, errors));
    }
}
