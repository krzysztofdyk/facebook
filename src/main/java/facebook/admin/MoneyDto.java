package facebook.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Amount in the currency of the account; negative for a correction. */
@NoArgsConstructor
@AllArgsConstructor
@Data
public class MoneyDto {
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Amount to add, negative to subtract", example = "100.50")
    private BigDecimal money;
}
