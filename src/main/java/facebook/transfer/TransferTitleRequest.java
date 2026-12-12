package facebook.transfer;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import lombok.Getter;
import lombok.Setter;

import java.util.Set;
import java.util.TreeSet;

/** Body of PUT /transfers/{id}. Remembers any other field so that the request can be refused. */
@Getter
public class TransferTitleRequest {

    @Setter
    private String title;

    private final Set<String> forbiddenFields = new TreeSet<>();

    @JsonAnySetter
    void rejectField(String name, Object value) {
        forbiddenFields.add(name);
    }
}
