package facebook.balance;

import java.math.BigDecimal;
import java.util.Currency;

/**
 * The database stores amounts as whole minor units (1050 = 10.50 PLN, 1050 = 1050 JPY), the API
 * uses decimal amounts. This is the only place that converts between them.
 */
public final class Money {

    public static final String DEFAULT_CURRENCY = "PLN";
    private static final int DEFAULT_FRACTION_DIGITS = 2;

    private Money() {
    }

    /** Rejects amounts more precise than the currency allows instead of rounding them. */
    public static long toMinor(BigDecimal amount, String currency) {
        if (amount == null) {
            throw new InvalidMoneyException("Amount is required.");
        }
        int fractionDigits = requireCurrency(currency).getDefaultFractionDigits();
        try {
            return amount.movePointRight(fractionDigits).longValueExact();
        } catch (ArithmeticException e) {
            throw new InvalidMoneyException("Amount is too large or has more than " + fractionDigits
                    + " decimal places allowed for " + currency + ".");
        }
    }

    public static BigDecimal toMajor(Long minor, String currency) {
        return minor == null ? null : BigDecimal.valueOf(minor, fractionDigitsOf(currency));
    }

    /** Accepts ISO 4217 codes of currencies that have a minor unit defined. */
    public static Currency requireCurrency(String code) {
        Currency currency = find(code);
        if (currency == null) {
            throw new InvalidMoneyException("Currency must be a valid ISO 4217 code.");
        }
        return currency;
    }

    /** Old transfers may contain any text as currency; they must stay readable. */
    private static int fractionDigitsOf(String code) {
        Currency currency = find(code);
        return currency == null ? DEFAULT_FRACTION_DIGITS : currency.getDefaultFractionDigits();
    }

    private static Currency find(String code) {
        try {
            Currency currency = code == null ? null : Currency.getInstance(code);
            return currency == null || currency.getDefaultFractionDigits() < 0 ? null : currency;
        } catch (IllegalArgumentException unknownCode) {
            return null;
        }
    }
}
