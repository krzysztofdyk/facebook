package facebook.account;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sun.istack.NotNull;
import lombok.Builder;
import lombok.Data;
import lombok.ToString;


@Data
@Builder
public class AccountDto {

    @NotNull
    private String firstName;
    @NotNull
    private String lastName;
    private String email;
    private String city;
    private String login;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    private String password;
    /** Optional ISO 4217 code, PLN by default. Used only at registration. */
    private String currency;
}
