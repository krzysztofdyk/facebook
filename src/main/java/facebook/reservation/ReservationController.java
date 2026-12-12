package facebook.reservation;

import facebook.access.AccessService;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@AllArgsConstructor
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final ReservationRepository reservationRepository;
    private final AccessService accessService;

    @PostMapping("/{accountId}/{houseId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @ResponseStatus(HttpStatus.CREATED)
    public HttpStatus createReservation(@PathVariable Long accountId, @PathVariable Long houseId, @RequestBody ReservationDto reservationDto){
        reservationService.createReservation(accountId, houseId, reservationDto);
        return HttpStatus.CREATED;
    }

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    public List<ReservationDtoResponse> findAllReservations(){
        List<Reservation> reservationList = accessService.isAdmin()
                ? reservationRepository.findAll()
                : reservationRepository.findAllByAccount_Id(accessService.currentAccount().getAccountId());
        return reservationService.mapEntityToDtoList(reservationList);
    }

    @GetMapping("/{reservationId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnReservation(#reservationId)")
    @ResponseStatus(HttpStatus.OK)
    public ReservationDtoResponse findReservation(@PathVariable Long reservationId){
        Reservation reservation = reservationService.findReservation(reservationId);
        return reservationService.mapEntityToDto(reservation);
    }

    @PutMapping("/{reservationId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnReservation(#reservationId)")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReservationDtoResponse updateReservation(@PathVariable Long reservationId, @RequestBody ReservationDto reservationDto){
        Reservation reservation = reservationService.updateReservation(reservationId, reservationDto);
        return reservationService.mapEntityToDto(reservation);
    }

    @DeleteMapping("/{reservationId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnReservation(#reservationId)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public HttpStatus deleteReservation(@PathVariable Long reservationId){
        reservationService.deleteReservation(reservationId);
        return HttpStatus.NO_CONTENT;
    }
}
