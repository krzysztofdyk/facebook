package facebook.transfer;

import facebook.balance.BalanceOperationRepository;
import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Fails at the very last step, after the transfer and both balances were already written. */
@H2IntegrationTest
class TransferRollbackTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private TransferRepository transferRepository;
    @MockBean
    private BalanceOperationRepository operationRepository;

    @Test
    void failureLeavesNoPartialChanges() throws Exception {
        TestUser sender = users.create(AccountRole.Technican);
        TestUser receiver = users.create(AccountRole.Technican);
        when(operationRepository.save(any())).thenReturn(null).thenThrow(new IllegalStateException("simulated failure"));

        assertThrows(Exception.class, () -> sender.perform(post("/transfers/{id}", sender.id),
                Map.of("title", "t", "amount", 10, "currency", "PLN", "toAccountId", receiver.id)));

        verify(operationRepository, times(2)).save(any());
        assertEquals(10_000L, users.reload(sender).getBalance());
        assertEquals(10_000L, users.reload(receiver).getBalance());
        assertTrue(transferRepository.findAllByParty(sender.id).isEmpty());
    }
}
