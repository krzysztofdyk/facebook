package facebook.reservation;

import com.sun.istack.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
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
    @Schema(example = "21")
    private Long id;

    @NotNull
    @Schema(example = "2027-07-01")
    private LocalDate startDate;

    @NotNull
    @Schema(description = "Day of departure", example = "2027-07-04")
    private LocalDate endDate;

    @NotNull
    @Schema(example = "300")
    private Long totalPrice;

    @NotNull
    @Schema(example = "12")
    private Long accountId;

    /** Null for older reservations, which were saved without their house. */
    @Schema(description = "Empty in old reservations", nullable = true, example = "3")
    private Long houseId;
    /** Null when houseId is. */
    @Schema(description = "Empty when houseId is", nullable = true, example = "Lake house")
    private String houseName;
    @Schema(example = "3")
    private long nights;
}
