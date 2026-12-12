package facebook.reservation;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.time.LocalDate;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class ReservationDto {
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Day of arrival", example = "2027-07-01")
    private LocalDate startDate;

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Day of departure, later than startDate", example = "2027-07-04")
    private LocalDate endDate;
}
