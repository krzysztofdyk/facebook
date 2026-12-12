package facebook.config;

import java.util.List;

/** Carries variable names and reasons only, never the values. */
class InvalidEnvironmentException extends RuntimeException {

    private final List<String> problems;

    InvalidEnvironmentException(List<String> problems) {
        super("Invalid environment configuration: " + String.join("; ", problems));
        this.problems = problems;
    }

    List<String> getProblems() {
        return problems;
    }
}
