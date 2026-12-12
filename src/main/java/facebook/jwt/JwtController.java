package facebook.jwt;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Slf4j
//@RequestMapping("/api")
public class JwtController {

    @Autowired
    private AuthenticationService authenticationService;

    @PostMapping("/authenticate")
    public JwtResponse authenticate(@RequestBody JwtRequest jwtRequest) {
        log.info("User {} tries to log in.", jwtRequest.getLogin());
        return authenticationService.authenticate(jwtRequest);
    }
}
