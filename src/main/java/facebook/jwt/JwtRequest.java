package facebook.jwt;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class JwtRequest {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "anna")
    private String login;
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "password", example = "my-password-1")
    private String password;

}
