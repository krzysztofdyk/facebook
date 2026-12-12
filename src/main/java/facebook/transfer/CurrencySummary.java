package facebook.transfer;

import facebook.balance.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Value;

import java.math.BigDecimal;

@Value
public class CurrencySummary {

    @Schema(example = "PLN")
    String currency;
    @Schema(example = "12.50")
    BigDecimal total;
    @Schema(example = "2")
    long count;

    static CurrencySummary of(CurrencyTotal row) {
        return new CurrencySummary(row.getCurrency(), Money.toMajor(row.getTotal(), row.getCurrency()), row.getCount());
    }
}
