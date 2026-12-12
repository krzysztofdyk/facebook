package facebook.transfer;

import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface TransferIdempotencyRepository extends Repository<TransferIdempotency, Long> {

    Optional<TransferIdempotency> findByAccountIdAndIdempotencyKey(Long accountId, String idempotencyKey);

    TransferIdempotency save(TransferIdempotency idempotency);
}
