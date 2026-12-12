package facebook.balance;

import lombok.Value;

import java.math.BigDecimal;
import java.time.Instant;

/** One change of a balance. The administrator who made a correction is not shown. */
@Value
public class BalanceOperationDtoResponse {

    Long id;
    BalanceOperationType type;
    /** Negative when money left the account. */
    BigDecimal amount;
    BigDecimal balanceAfter;
    String currency;
    /** Null when the change was not a transfer. */
    Long transferId;
    Instant performedAt;

    static BalanceOperationDtoResponse of(BalanceOperation operation) {
        String currency = operation.getCurrency();
        return new BalanceOperationDtoResponse(operation.getId(), operation.getType(),
                Money.toMajor(operation.getAmount(), currency), Money.toMajor(operation.getBalanceAfter(), currency),
                currency, operation.getTransferId(), operation.getPerformedAt());
    }
}
