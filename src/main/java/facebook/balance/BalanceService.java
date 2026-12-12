package facebook.balance;

import facebook.account.Account;
import facebook.account.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * The only way to change a balance. Every change is an atomic update that cannot end below zero
 * and leaves a BalanceOperation in the same transaction.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class BalanceService {

    private final AccountRepository accountRepository;
    private final BalanceOperationRepository operationRepository;

    /** Records the balance a new account starts with. */
    public void recordOpening(Account account) {
        if (account.getBalance() != 0) {
            record(account.getId(), account.getCurrency(), account.getBalance(), account.getBalance(),
                    BalanceOperationType.OPENING, null, account.getId());
        }
    }

    /** Returns false and changes nothing when the balance is too low. */
    public boolean change(Long accountId, String currency, long amount, BalanceOperationType type,
                          Long transferId, Long performedByAccountId) {
        if (accountRepository.addToBalance(accountId, amount) == 0) {
            return false;
        }
        record(accountId, currency, amount, accountRepository.findBalance(accountId), type, transferId, performedByAccountId);
        return true;
    }

    private void record(Long accountId, String currency, long amount, long balanceAfter, BalanceOperationType type,
                        Long transferId, Long performedByAccountId) {
        operationRepository.save(BalanceOperation.builder()
                .accountId(accountId).currency(currency).amount(amount).balanceAfter(balanceAfter)
                .type(type).transferId(transferId).performedByAccountId(performedByAccountId)
                .performedAt(Instant.now()).build());
    }
}
