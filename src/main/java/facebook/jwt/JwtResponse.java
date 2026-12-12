package facebook.jwt;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.Instant;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class JwtResponse {

    private String idJava;
    private String loginJava;
    /** Same value as token, kept for older clients. */
    @ToString.Exclude
    private String jwtTokenJava;
    @ToString.Exclude
    private String token;
    private Instant expiresAt;
    /** ADMIN or USER: what the account may do. The exact position is accountRole of the account. */
    private String role;
}
