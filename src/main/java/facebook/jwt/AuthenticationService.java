package facebook.jwt;

import facebook.access.AccountPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final JWTUtility jwtUtility;
    private final AuthenticationManager authenticationManager;
    private final LoginAttemptLimiter attemptLimiter;

    public JwtResponse authenticate(JwtRequest jwtRequest, String clientAddress) {
        String login = jwtRequest.getLogin();
        attemptLimiter.begin(clientAddress, login);
        AccountPrincipal principal;
        try {
            principal = (AccountPrincipal) authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(login, jwtRequest.getPassword())).getPrincipal();
        } catch (BadCredentialsException | DisabledException e) {
            // One answer for a wrong password, an unknown login and an inactive account.
            log.info("Login failed for user: {}", login);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        attemptLimiter.succeeded(clientAddress, login);
        log.info("User {} logged in.", principal.getUsername());
        return new JwtResponse(String.valueOf(principal.getAccountId()), principal.getUsername(),
                jwtUtility.generateToken(principal));
    }
}
