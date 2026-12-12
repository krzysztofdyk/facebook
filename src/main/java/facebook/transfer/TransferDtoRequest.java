package facebook.transfer;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@NoArgsConstructor
@AllArgsConstructor
@Data
public class TransferDtoRequest {
    private String title;
    private BigDecimal amount;
    private String currency;
    private Long toAccountId;
}
