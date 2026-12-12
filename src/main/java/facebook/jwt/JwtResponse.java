package facebook.jwt;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class JwtResponse {

    private String idJava;
    private String loginJava;
    @ToString.Exclude
    private String jwtTokenJava;

}
