package facebook.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

class InvalidEnvironmentFailureAnalyzer extends AbstractFailureAnalyzer<InvalidEnvironmentException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, InvalidEnvironmentException cause) {
        String description = "Required environment variables are missing or invalid:\n\n    - "
                + String.join("\n    - ", cause.getProblems());
        String action = "Set them in the environment, or copy .env.example to .env and fill it in.\n"
                + "The .env file is read from the working directory: " + System.getProperty("user.dir");
        return new FailureAnalysis(description, action, cause);
    }
}
