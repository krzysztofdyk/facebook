package facebook.jwt;

import facebook.access.AccountPrincipal;
import facebook.account.AccountRepository;
import facebook.account.AccountService;
import facebook.exeptions.FieldErrors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final JWTUtility jwtUtility;
    private final AuthenticationManager authenticationManager;
    private final LoginAttemptLimiter attemptLimiter;
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;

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
        String token = jwtUtility.generateToken(principal);
        return new JwtResponse(String.valueOf(principal.getAccountId()), principal.getUsername(), token, token,
                jwtUtility.getExpirationDateFromToken(token).toInstant(), roleOf(principal));
    }

    /**
     * The current password is asked for and limited like a login, so a stolen token is not enough to
     * take over the account. The answer is 400, because 401 would mean that the token has expired.
     */
    @Transactional
    public void changePassword(AccountPrincipal principal, PasswordChangeRequest request, String clientAddress) {
        FieldErrors errors = new FieldErrors();
        if (request.getCurrentPassword() == null || request.getCurrentPassword().isEmpty()) {
            errors.add("currentPassword", "Current password is required.");
        }
        AccountService.checkPassword(errors, "newPassword", request.getNewPassword());
        errors.throwIfAny();

        String login = principal.getUsername();
        attemptLimiter.begin(clientAddress, login);
        String stored = accountRepository.findById(principal.getAccountId()).orElseThrow().getPassword();
        if (!passwordEncoder.matches(request.getCurrentPassword(), stored)) {
            log.info("Password change refused for user: {}", login);
            errors.add("currentPassword", "Current password is wrong.");
            errors.throwIfAny();
        }
        attemptLimiter.succeeded(clientAddress, login);
        accountRepository.updatePassword(principal.getAccountId(), passwordEncoder.encode(request.getNewPassword()));
        log.info("User {} changed the password.", login);
    }

    private static String roleOf(AccountPrincipal principal) {
        return principal.getAuthorities().iterator().next().getAuthority().substring("ROLE_".length());
    }
}
