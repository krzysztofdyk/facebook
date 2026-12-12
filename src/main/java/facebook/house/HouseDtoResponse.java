package facebook.house;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Value;

@Value
public class HouseDtoResponse {

    @Schema(example = "3")
    long id;
    @Schema(description = "Empty only in houses added before it was required", nullable = true, example = "Lake house")
    String name;
    @Schema(description = "Price of one night. Empty only in old houses, which then cannot be reserved", nullable = true, example = "100")
    Long unitPrice;
    @Schema(nullable = true, example = "50")
    Long area;
    @Schema(nullable = true, example = "By the lake")
    String description;

    static HouseDtoResponse of(House house) {
        return new HouseDtoResponse(house.getId(), house.getName(), house.getUnitPrice(), house.getArea(), house.getDescription());
    }
}
