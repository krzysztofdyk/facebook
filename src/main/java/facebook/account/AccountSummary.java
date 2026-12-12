package facebook.account;

import lombok.Value;

/** What another user may see about an account, for example as the other side of a transfer. No balance, email or login. */
@Value
public class AccountSummary {

    Long id;
    String firstName;
    String lastName;
    String currency;

    public static AccountSummary of(Account account) {
        return new AccountSummary(account.getId(), account.getFirstName(), account.getLastName(), account.getCurrency());
    }
}
