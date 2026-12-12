package facebook.reservation;

import com.sun.istack.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class ReservationDtoResponse {
    @NotNull
    private Long id;

    @NotNull
    private LocalDate startDate;

    @NotNull
    private LocalDate endDate;

    @NotNull
    private Long totalPrice;

    @NotNull
    private Long accountId;

    /** Null for older reservations, which were saved without their house. */
    private Long houseId;
    /** Null when houseId is. */
    private String houseName;
    private long nights;
}
