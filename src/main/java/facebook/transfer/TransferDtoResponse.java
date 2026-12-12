package facebook.transfer;

import facebook.account.AccountSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class TransferDtoResponse {
    @Schema(example = "7")
    private Long id;
    @Schema(nullable = true, example = "Rent")
    private String title;
    @Schema(example = "10.50")
    private BigDecimal amount;
    @Schema(example = "PLN")
    private String currency;
    @Schema(example = "12")
    private Long fromAccountId;
    @Schema(example = "15")
    private Long toAccountId;
    private AccountSummary fromAccount;
    private AccountSummary toAccount;
    /** When the transfer was made, in UTC. The two fields below say the same in the time zone of the server. */
    @Schema(description = "When the transfer was made, in UTC, for example 2026-12-31T14:30:00Z", nullable = true)
    private Instant createdAt;
    @Schema(description = "Date in the time zone of the server. Prefer createdAt", nullable = true, example = "2026-12-31")
    private LocalDate localDate;
    @Schema(description = "Time in the time zone of the server. Prefer createdAt", type = "string", nullable = true, example = "15:30:00")
    private LocalTime localTime;
}


