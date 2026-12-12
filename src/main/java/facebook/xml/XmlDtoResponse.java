package facebook.xml;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@AllArgsConstructor
@Builder
public class XmlDtoResponse {
    private long id;
    private String name;
}
