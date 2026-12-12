package facebook.account;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;
import lombok.ToString;


@Data
@Builder
public class AccountDto {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Anna")
    private String firstName;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Nowak")
    private String lastName;
    @Schema(description = "Required at registration. When editing, a missing one stays as it was", maxLength = 255, example = "anna@example.com")
    private String email;
    @Schema(description = "Optional. When editing, a missing one stays as it was and an empty one is cleared", maxLength = 255, example = "Krakow")
    private String city;
    @Schema(description = "Required at registration, ignored when editing. Letters, digits and . _ @ + -, unique regardless of letter case", minLength = 3, maxLength = 100, example = "anna")
    private String login;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    @Schema(description = "Required at registration, ignored when editing. At most 72 bytes", format = "password", minLength = 8, example = "my-password-1")
    private String password;
    /** Optional ISO 4217 code, PLN by default. Used only at registration. */
    @Schema(description = "ISO 4217 code, PLN when missing. Ignored when editing", example = "PLN")
    private String currency;
}
