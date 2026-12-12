package facebook.transfer;

import lombok.Value;

/** Row of a query: sum in minor units. */
@Value
public class CurrencyTotal {

    String currency;
    Long total;
    Long count;
}
