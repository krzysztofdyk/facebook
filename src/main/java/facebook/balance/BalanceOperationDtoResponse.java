package facebook.balance;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Value;

import java.math.BigDecimal;
import java.time.Instant;

/** One change of a balance. The administrator who made a correction is not shown. */
@Value
public class BalanceOperationDtoResponse {

    @Schema(example = "31")
    Long id;
    @Schema(description = "OPENING: balance from before the history was kept", example = "TRANSFER_OUT")
    BalanceOperationType type;
    /** Negative when money left the account. */
    @Schema(description = "Negative when money left the account", example = "-10.50")
    BigDecimal amount;
    @Schema(example = "90.00")
    BigDecimal balanceAfter;
    @Schema(example = "PLN")
    String currency;
    /** Null when the change was not a transfer. */
    @Schema(description = "Empty when the change was not a transfer", nullable = true, example = "7")
    Long transferId;
    @Schema(description = "UTC, for example 2026-12-31T14:30:00Z")
    Instant performedAt;

    static BalanceOperationDtoResponse of(BalanceOperation operation) {
        String currency = operation.getCurrency();
        return new BalanceOperationDtoResponse(operation.getId(), operation.getType(),
                Money.toMajor(operation.getAmount(), currency), Money.toMajor(operation.getBalanceAfter(), currency),
                currency, operation.getTransferId(), operation.getPerformedAt());
    }
}
