package facebook.account;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sun.istack.NotNull;
import facebook.balance.Money;
import facebook.enums.AccountRole;
import facebook.enums.AccountStatus;
import facebook.enums.KeyStatus;
import facebook.image.Image;
import facebook.transfer.Transfer;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import javax.persistence.*;
import java.util.Collection;
import java.util.List;

@Builder
@Entity
@Table(uniqueConstraints = {
        @UniqueConstraint(name = "uk_account_login", columnNames = "login"),
        @UniqueConstraint(name = "uk_account_email", columnNames = "email")})
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Account implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String login;

    @JsonIgnore
    @ToString.Exclude
    private String password;

    @Enumerated()
    @NotNull
    private KeyStatus keyStatus;

    @NotNull
    private String firstName;

    @NotNull
    private String lastName;

    private String email;
    private String city;

    @Enumerated()
    @NotNull
    private AccountStatus accountStatus;

    @Enumerated()
    @NotNull
    private AccountRole accountRole;

    @NotNull
    private Boolean available;

    /** Minor units of the account currency. No setter and not updatable: only BalanceService changes it. */
    @Setter(AccessLevel.NONE)
    @Column(updatable = false)
    private Long balance;

    /** ISO 4217 code, fixed when the account is created. Accounts from before this column have null. */
    @Setter(AccessLevel.NONE)
    @Column(length = 3, updatable = false)
    private String currency;

    @OneToMany(mappedBy = "fromAccount")
    private List<Transfer> transferList;

    @OneToOne(mappedBy = "account")
    private Image image;

    public String getCurrency() {
        return currency == null ? Money.DEFAULT_CURRENCY : currency;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return null;
    }

    @Override
    public String getUsername() {
        return login;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
