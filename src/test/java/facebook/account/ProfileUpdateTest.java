package facebook.account;

import facebook.enums.AccountRole;
import facebook.support.H2IntegrationTest;
import facebook.support.TestUsers;
import facebook.support.TestUsers.TestUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@H2IntegrationTest
class ProfileUpdateTest {

    @Autowired
    private TestUsers users;
    @Autowired
    private AccountService accountService;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    /** The profile transaction has read balance 10_000 before another transaction commits 10_050. */
    @Test
    void keepsBalanceCommittedByAnotherTransaction() throws Exception {
        TestUser user = users.create(AccountRole.Technican);
        TransactionTemplate profileTransaction = new TransactionTemplate(transactionManager);
        TransactionTemplate otherTransaction = new TransactionTemplate(transactionManager);
        otherTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        profileTransaction.executeWithoutResult(status -> {
            Account stale = accountRepository.findById(user.id).orElseThrow();
            otherTransaction.executeWithoutResult(inner -> accountRepository.addToBalance(user.id, 50L));
            assertEquals(10_000L, stale.getBalance());

            accountService.updateAccount(user.id, AccountDto.builder()
                    .firstName("New").lastName("Name").email("profile@example.com").city("Gdynia").build());
        });

        Account saved = users.reload(user);
        assertEquals("Gdynia", saved.getCity());
        assertEquals(10_050L, saved.getBalance());
    }
}
