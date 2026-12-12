package facebook.balance;

import org.springframework.data.repository.Repository;

import java.util.List;

/** Append-only on purpose: no delete methods. */
public interface BalanceOperationRepository extends Repository<BalanceOperation, Long> {

    BalanceOperation save(BalanceOperation operation);

    List<BalanceOperation> findAllByAccountIdOrderById(Long accountId);
}
