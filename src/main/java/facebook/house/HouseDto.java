package facebook.house;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class HouseDto {

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 255, example = "Lake house")
    private String name;
    /** Whole number. Read as a decimal, because Jackson would silently cut 10.99 to 10 for a Long. */
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Price of one night, a whole number", type = "integer", format = "int64", minimum = "0", example = "100")
    private BigDecimal unitPrice;
    /** Whole number, as above. */
    @Schema(description = "Whole number", type = "integer", format = "int64", minimum = "0", example = "50")
    private BigDecimal area;
    @Schema(maxLength = 255, example = "By the lake")
    private String description;
}
