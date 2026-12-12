package facebook.exeptions;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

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
}
