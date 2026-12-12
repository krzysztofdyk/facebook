package facebook.reservation;

import lombok.*;
import java.time.LocalDate;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class ReservationDto {
    private LocalDate startDate;

    private LocalDate endDate;
}
