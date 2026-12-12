package facebook.transfer;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import java.time.Instant;

/** Links an Idempotency-Key used by an account with the transfer it created. */
@Entity
@Immutable
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_transfer_idempotency_account_key",
        columnNames = {"account_id", "idempotency_key"}))
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TransferIdempotency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private Long accountId;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    /** SHA-256 of the request, to detect the key being reused for a different transfer. */
    @Column(nullable = false, length = 64)
    private String requestHash;

    @Column(nullable = false)
    private Long transferId;

    @Column(nullable = false)
    private Instant createdAt;
}
