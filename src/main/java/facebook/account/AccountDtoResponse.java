package facebook.account;

import com.sun.istack.NotNull;
import facebook.enums.AccountRole;
import facebook.enums.AccountStatus;
import facebook.enums.KeyStatus;
import facebook.transfer.Transfer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.List;


@Data
@Builder
public class AccountDtoResponse {
    @Schema(example = "12")
    private Long id;
    @Schema(example = "anna")
    private String login;
    @Schema(description = "Profile photo, for /api/images/download/{imageId}", nullable = true, example = "5")
    private Long imageId;
    @Enumerated(EnumType.STRING)
    @Schema(description = "An inactive account cannot log in")
    private KeyStatus keyStatus;
    @Schema(example = "Anna")
    private String firstName;
    @Schema(example = "Nowak")
    private String lastName;
    @Schema(nullable = true, example = "anna@example.com")
    private String email;
    @Schema(nullable = true, example = "Krakow")
    private String city;
    @Enumerated(EnumType.STRING)
    private AccountStatus accountStatus;
    @Enumerated(EnumType.STRING)
    @Schema(description = "Admin has the rights of ADMIN, the others of USER")
    private AccountRole accountRole;
    @Schema(example = "true")
    private Boolean available;
    @Schema(example = "100.50")
    private BigDecimal balance;
    @Schema(example = "PLN")
    private String currency;
    @Schema(description = "Transfers sent from this account", example = "[7, 9]")
    private List<Long> transferIdList;
}
