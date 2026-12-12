package facebook.admin;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * One-off command: start the application with the --init-admin argument. It creates the first
 * administrator and exits. A normal start does nothing here, even if the ADMIN_* variables are set.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitCommand implements ApplicationRunner {

    static final String ARGUMENT = "init-admin";

    private final AdminInitializer adminInitializer;
    private final Environment environment;
    private final ConfigurableApplicationContext context;

    @Override
    public void run(ApplicationArguments arguments) {
        if (arguments.containsOption(ARGUMENT)) {
            int exitCode = createAdmin();
            System.exit(SpringApplication.exit(context, () -> exitCode));
        }
    }

    int createAdmin() {
        try {
            adminInitializer.createFirstAdmin(environment.getProperty("ADMIN_LOGIN"),
                    environment.getProperty("ADMIN_PASSWORD"), environment.getProperty("ADMIN_EMAIL"));
            log.info("First administrator was created. Remove the ADMIN_* variables now.");
            return 0;
        } catch (IllegalStateException | ResponseStatusException e) {
            log.error("Administrator was not created: {}", e.getMessage());
            return 1;
        }
    }
}
