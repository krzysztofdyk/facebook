package facebook.account;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private AccountService accountService;

    @Test
    void acceptsNewValidEmail() {
        assertDoesNotThrow(() -> accountService.validateEmail("kris@example.com"));
    }

    @Test
    void rejectsMalformedOrMissingEmail() {
        assertEquals(HttpStatus.BAD_REQUEST, statusFor("not-an-email"));
        assertEquals(HttpStatus.BAD_REQUEST, statusFor(null));
    }

    @Test
    void rejectsEmailThatAlreadyExists() {
        when(accountRepository.existsByEmailIgnoreCase("kris@example.com")).thenReturn(true);

        assertEquals(HttpStatus.CONFLICT, statusFor("kris@example.com"));
    }

    private HttpStatus statusFor(String email) {
        return assertThrows(ResponseStatusException.class, () -> accountService.validateEmail(email)).getStatus();
    }
}
