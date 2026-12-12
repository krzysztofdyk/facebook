package facebook.jwt;

import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

@RestController
@RequiredArgsConstructor
@Tag(name = "Login")
public class JwtController {

    private final AuthenticationService authenticationService;

    @PostMapping("/authenticate")
    @Operation(summary = "Log in", description = "Returns a token for the Authorize button and for the header `Authorization: Bearer <token>`. "
            + "After 5 failed attempts the login is blocked for this client for up to 15 minutes; the header Retry-After says how many seconds are left.")
    @SecurityRequirements
    @ErrorResponse(code = 401, message = "Invalid credentials")
    @ErrorResponse(code = 429, message = "Too many failed login attempts.")
    public JwtResponse authenticate(@RequestBody JwtRequest jwtRequest, HttpServletRequest request) {
        return authenticationService.authenticate(jwtRequest, request.getRemoteAddr());
    }
}
