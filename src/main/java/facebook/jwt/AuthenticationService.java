package facebook.jwt;

import facebook.account.Account;
import facebook.account.AccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthenticationService {

    @Autowired
    private JWTUtility jwtUtility;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private UserService userService;

    @Autowired
    private AccountRepository accountRepository;

    public JwtResponse authenticate(JwtRequest jwtRequest) {
        log.info("Authentication: start");
        try {
            UsernamePasswordAuthenticationToken authenticationToken = new UsernamePasswordAuthenticationToken(jwtRequest.getLogin(), jwtRequest.getPassword());
            authenticationManager.authenticate(authenticationToken);
        } catch (BadCredentialsException e) {
            log.info("Login failed for user: {}, bad credentials", jwtRequest.getLogin());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        final UserDetails userDetails = userService.loadUserByUsername(jwtRequest.getLogin());
        final String token = jwtUtility.generateToken(userDetails);
        log.info("Authentication: end");
        Account account = accountRepository.findByLogin(userDetails.getUsername()).orElseThrow();
        log.info("Login: " + userDetails.getUsername());
        log.info("Token: " + token);
        return new JwtResponse(String.valueOf(account.getId()), userDetails.getUsername(), token);
    }
}
