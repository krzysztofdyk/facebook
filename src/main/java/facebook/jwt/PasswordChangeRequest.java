package facebook.jwt;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.ToString;

@Data
public class PasswordChangeRequest {

    @ToString.Exclude
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "my-password-1")
    private String currentPassword;
    @ToString.Exclude
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", minLength = 8, description = "At most 72 bytes", example = "my-password-2")
    private String newPassword;
}
