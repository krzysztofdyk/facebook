package facebook.jwt;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.Instant;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class JwtResponse {

    @Schema(description = "Id of the account, as a text", example = "12")
    private String idJava;
    @Schema(example = "anna")
    private String loginJava;
    /** Same value as token, kept for older clients. */
    @ToString.Exclude
    @Schema(description = "Same value as token, kept for older clients", example = "eyJhbGciOiJIUzUxMiJ9...")
    private String jwtTokenJava;
    @ToString.Exclude
    @Schema(description = "Value for the header Authorization: Bearer", example = "eyJhbGciOiJIUzUxMiJ9...")
    private String token;
    @Schema(description = "When the token stops working, in UTC, for example 2026-12-31T19:30:00Z")
    private Instant expiresAt;
    /** ADMIN or USER: what the account may do. The exact position is accountRole of the account. */
    @Schema(description = "What the account may do", allowableValues = {"USER", "ADMIN"}, example = "USER")
    private String role;
}
