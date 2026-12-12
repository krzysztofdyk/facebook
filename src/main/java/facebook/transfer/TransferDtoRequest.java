package facebook.transfer;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@NoArgsConstructor
@AllArgsConstructor
@Data
public class TransferDtoRequest {
    @Schema(maxLength = 255, example = "Rent")
    private String title;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "More than zero, with at most the decimal places of the currency", example = "10.50")
    private BigDecimal amount;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Must be the currency of both accounts", example = "PLN")
    private String currency;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "From /api/accounts/lookup", example = "15")
    private Long toAccountId;
}
