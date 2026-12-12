package facebook.xml;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@AllArgsConstructor
@Builder
public class XmlDtoResponse {
    @Schema(example = "8")
    private long id;
    @Schema(example = "report.xml")
    private String name;
}
