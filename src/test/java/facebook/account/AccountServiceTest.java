package facebook.account;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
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
        when(accountRepository.findAll()).thenReturn(List.of());

        assertDoesNotThrow(() -> accountService.validateEmail("kris@example.com"));
    }

    @Test
    void rejectsMalformedEmail() {
        when(accountRepository.findAll()).thenReturn(List.of());

        assertThrows(IllegalArgumentException.class, () -> accountService.validateEmail("not-an-email"));
    }

    @Test
    void rejectsEmailThatAlreadyExists() {
        Account existing = new Account();
        existing.setEmail("kris@example.com");
        when(accountRepository.findAll()).thenReturn(List.of(existing));

        assertThrows(IllegalArgumentException.class, () -> accountService.validateEmail("kris@example.com"));
    }
}
