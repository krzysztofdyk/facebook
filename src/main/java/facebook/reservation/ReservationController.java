package facebook.reservation;

import facebook.access.AccessService;
import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@AllArgsConstructor
@RequestMapping("/api/reservations")
@Tag(name = "Reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final ReservationRepository reservationRepository;
    private final AccessService accessService;

    @PostMapping("/{accountId}/{houseId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Reserve a house", description = "At least one night, starting today at the earliest. endDate is the day of departure.")
    @ErrorResponse(code = 400, message = "End date must be later than start date.", field = "endDate")
    @ErrorResponse(code = 400, message = "Start date cannot be in the past.", field = "startDate")
    @ErrorResponse(code = 404, message = "House was not found.")
    @ErrorResponse(code = 409, message = "The house is already reserved on these dates.")
    @ErrorResponse(code = 409, message = "The account is inactive.")
    public ReservationDtoResponse createReservation(@PathVariable Long accountId, @PathVariable Long houseId, @RequestBody ReservationDto reservationDto){
        return reservationService.mapEntityToDto(reservationService.createReservation(accountId, houseId, reservationDto));
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "List reservations", description = "A USER gets own reservations, an ADMIN all of them.")
    public List<ReservationDtoResponse> findAllReservations(){
        List<Reservation> reservationList = accessService.isAdmin()
                ? reservationRepository.findAll()
                : reservationRepository.findAllByAccount_Id(accessService.currentAccount().getAccountId());
        return reservationService.mapEntityToDtoList(reservationList);
    }

    @GetMapping("/{reservationId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnReservation(#reservationId)")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get a reservation")
    @ErrorResponse(code = 404, message = "Reservation was not found.")
    public ReservationDtoResponse findReservation(@PathVariable Long reservationId){
        Reservation reservation = reservationService.findReservation(reservationId);
        return reservationService.mapEntityToDto(reservation);
    }

    @PutMapping("/{reservationId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnReservation(#reservationId)")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Change the dates", description = "The price is counted again. A stay that has started must keep its startDate.")
    @ErrorResponse(code = 400, message = "End date must be later than start date.", field = "endDate")
    @ErrorResponse(code = 404, message = "Reservation was not found.")
    @ErrorResponse(code = 409, message = "The house is already reserved on these dates.")
    public ReservationDtoResponse updateReservation(@PathVariable Long reservationId, @RequestBody ReservationDto reservationDto){
        Reservation reservation = reservationService.updateReservation(reservationId, reservationDto);
        return reservationService.mapEntityToDto(reservation);
    }

    @DeleteMapping("/{reservationId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnReservation(#reservationId)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel a reservation")
    @ErrorResponse(code = 404, message = "Reservation was not found.")
    public void deleteReservation(@PathVariable Long reservationId){
        reservationService.deleteReservation(reservationId);
    }
}
