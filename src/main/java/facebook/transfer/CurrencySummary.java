package facebook.transfer;

import facebook.balance.Money;
import lombok.Value;

import java.math.BigDecimal;

@Value
public class CurrencySummary {

    String currency;
    BigDecimal total;
    long count;

    static CurrencySummary of(CurrencyTotal row) {
        return new CurrencySummary(row.getCurrency(), Money.toMajor(row.getTotal(), row.getCurrency()), row.getCount());
    }
}
