package facebook.admin;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Amount in the currency of the account; negative for a correction. */
@NoArgsConstructor
@AllArgsConstructor
@Data
public class MoneyDto {
    private BigDecimal money;
}
