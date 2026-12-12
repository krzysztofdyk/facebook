package facebook.account;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Value;

/** What another user may see about an account, for example as the other side of a transfer. No balance, email or login. */
@Value
public class AccountSummary {

    @Schema(example = "15")
    Long id;
    @Schema(example = "Jan")
    String firstName;
    @Schema(example = "Kowalski")
    String lastName;
    @Schema(example = "PLN")
    String currency;

    public static AccountSummary of(Account account) {
        return new AccountSummary(account.getId(), account.getFirstName(), account.getLastName(), account.getCurrency());
    }
}
