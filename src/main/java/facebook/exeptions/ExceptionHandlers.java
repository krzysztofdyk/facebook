package facebook.exeptions;

import facebook.jwt.TooManyLoginAttemptsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@ControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class ExceptionHandlers {

    @ExceptionHandler(TransferException.class)
    public ResponseEntity<String> handleException(TransferException exception){
        return ResponseEntity.status(exception.httpStatus).body(exception.getMessage());
    }

    /** Lock timeout or deadlock: the transaction was rolled back, so the request can be repeated. */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<String> handleLockFailure(PessimisticLockingFailureException exception) {
        log.warn("Operation rolled back because an account was locked: {}", exception.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT).body("The account is busy, please try again.");
    }

    /** For example a login taken by a parallel request, or deleting a house that has reservations. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleConstraintViolation(DataIntegrityViolationException exception) {
        log.warn("Operation rolled back by a database constraint: {}", exception.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.CONFLICT).body("The change conflicts with existing data.");
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<String> handleTooManyLogins(TooManyLoginAttemptsException exception) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfterSeconds()))
                .body(exception.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<String> handleTooLargeFile(MaxUploadSizeExceededException exception) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body("The file is too large.");
    }
}
