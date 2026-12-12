package facebook.house;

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

    private String name;
    /** Whole number. Read as a decimal, because Jackson would silently cut 10.99 to 10 for a Long. */
    private BigDecimal unitPrice;
    /** Whole number, as above. */
    private BigDecimal area;
    private String description;
}
