package facebook.image;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@AllArgsConstructor
@Builder
public class ImageDtoResponse {
    @Schema(example = "5")
    private long id;
    @Schema(example = "12")
    private long accountId;
    @Schema(example = "photo.png")
    private String imageName;
}
