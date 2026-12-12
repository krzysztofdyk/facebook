package facebook.transfer;

import facebook.account.AccountSummary;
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
    private Long id;
    private String title;
    private BigDecimal amount;
    private String currency;
    private Long fromAccountId;
    private Long toAccountId;
    private AccountSummary fromAccount;
    private AccountSummary toAccount;
    /** When the transfer was made, in UTC. The two fields below say the same in the time zone of the server. */
    private Instant createdAt;
    private LocalDate localDate;
    private LocalTime localTime;
}


