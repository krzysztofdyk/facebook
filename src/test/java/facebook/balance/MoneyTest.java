package facebook.balance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({"10.5, PLN, 1050", "10.50, EUR, 1050", "10, PLN, 1000", "-0.01, PLN, -1", "1050, JPY, 1050",
            "10.00, JPY, 10", "1.234, KWD, 1234"})
    void convertsToMinorUnits(BigDecimal amount, String currency, long minor) {
        assertEquals(minor, Money.toMinor(amount, currency));
    }

    @ParameterizedTest
    @CsvSource({"10.555, PLN", "0.001, EUR", "10.5, JPY", "1.2345, KWD", "1e30, PLN", "1e-2000000000, PLN",
            "1, pln", "1, ABC", "1, XXX", "1, ''", "1,", ", PLN"})
    void rejectsWrongPrecisionSizeOrCurrency(BigDecimal amount, String currency) {
        assertThrows(InvalidMoneyException.class, () -> Money.toMinor(amount, currency));
    }

    @Test
    void convertsToDecimalAmount() {
        assertEquals(new BigDecimal("10.50"), Money.toMajor(1050L, "PLN"));
        assertEquals(new BigDecimal("1050"), Money.toMajor(1050L, "JPY"));
        assertEquals(new BigDecimal("10.50"), Money.toMajor(1050L, "old text"));
        assertNull(Money.toMajor(null, "PLN"));
    }
}
