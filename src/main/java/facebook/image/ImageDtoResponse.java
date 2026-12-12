package facebook.image;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@AllArgsConstructor
@Builder
public class ImageDtoResponse {
    private long id;
    private long accountId;
    private String imageName;
}
