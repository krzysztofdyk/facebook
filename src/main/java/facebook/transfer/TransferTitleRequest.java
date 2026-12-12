package facebook.transfer;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.Set;
import java.util.TreeSet;

/** Body of PUT /transfers/{id}. Remembers any other field so that the request can be refused. */
@Getter
public class TransferTitleRequest {

    @Setter
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Rent for December")
    private String title;

    @Schema(hidden = true)
    private final Set<String> forbiddenFields = new TreeSet<>();

    @JsonAnySetter
    void rejectField(String name, Object value) {
        forbiddenFields.add(name);
    }
}
