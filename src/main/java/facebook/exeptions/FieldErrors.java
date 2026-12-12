package facebook.exeptions;

import java.util.LinkedHashMap;
import java.util.Map;

/** Collects everything wrong with a request, so that a form can show all its errors at once. */
public class FieldErrors {

    /** Length of the text columns in the database. */
    private static final int MAX_TEXT_LENGTH = 255;

    private final Map<String, String> errors = new LinkedHashMap<>();

    /** Only the first error of a field is kept. */
    public void add(String field, String message) {
        errors.putIfAbsent(field, message);
    }

    public void checkRequiredText(String field, String label, String value) {
        if (value == null || value.isBlank()) {
            add(field, label + " is required.");
        }
        checkText(field, label, value);
    }

    public void checkText(String field, String label, String value) {
        if (value == null) {
            return;
        }
        if (value.length() > MAX_TEXT_LENGTH) {
            add(field, label + " is too long.");
        }
        // PostgreSQL cannot store this character.
        if (value.indexOf('\0') >= 0) {
            add(field, label + " contains a forbidden character.");
        }
    }

    public void throwIfAny() {
        if (!errors.isEmpty()) {
            throw new InvalidFieldsException(errors);
        }
    }
}
