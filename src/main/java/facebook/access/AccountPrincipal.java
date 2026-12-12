package facebook.access;

import facebook.account.Account;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.List;

/** The logged-in account, loaded from the database by the login stored in the JWT. Disabled when inactive. */
public class AccountPrincipal extends User {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_USER = "ROLE_USER";

    private final Long accountId;

    public AccountPrincipal(Account account) {
        super(account.getLogin(), account.getPassword(), account.getKeyStatus() == KeyStatus.Active, true, true, true,
                List.of(new SimpleGrantedAuthority(authorityOf(account.getAccountRole()))));
        this.accountId = account.getId();
    }

    public Long getAccountId() {
        return accountId;
    }

    /** Technican and HR have no extra rights, so anything other than Admin is a regular user. */
    private static String authorityOf(AccountRole role) {
        return role == AccountRole.Admin ? ROLE_ADMIN : ROLE_USER;
    }
}
