package facebook.reservation;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Value;

import java.time.LocalDate;

/** When a house is taken, without telling by whom. The end date is the day of departure, so it is free again. */
@Value
public class ReservedDates {

    @Schema(example = "2027-07-01")
    LocalDate startDate;
    @Schema(description = "Day of departure, already free", example = "2027-07-04")
    LocalDate endDate;
}
