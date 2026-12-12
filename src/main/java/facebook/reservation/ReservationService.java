package facebook.reservation;

import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.enums.KeyStatus;
import facebook.exeptions.FieldErrors;
import facebook.house.House;
import facebook.house.HouseRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

@AllArgsConstructor
@Service
@Slf4j
public class ReservationService {

    private static final int MAX_YEAR = 9999;

    private final ReservationRepository reservationRepository;
    private final HouseRepository houseRepository;
    private final AccountRepository accountRepository;

    @Transactional
    public Reservation createReservation(Long accountId,Long houseId, ReservationDto reservationDto)  {
        log.info("Reservation: start creation");
        Account account = accountRepository.findById(accountId).orElseThrow(() -> notFound("Account"));
        House house = houseRepository.findByIdForUpdate(houseId).orElseThrow(() -> notFound("House"));
        checkIfAccountIsActive(account);
        checkDates(reservationDto);
        checkIfStartDateIsNotInThePast(reservationDto.getStartDate());
        checkIfHouseIsAvailable(houseId, reservationDto, 0L);
        log.info("Reservation: check dates done ");
        Reservation reservation = new Reservation();
        reservation.setStartDate(reservationDto.getStartDate());
        reservation.setEndDate(reservationDto.getEndDate());
        reservation.setHouse(house);
        reservation.setAccount(account);
        reservation.setTotalPrice(countTheTotalPrice(reservationDto.getStartDate(), reservationDto.getEndDate(), unitPrice(house)));
        reservationRepository.save(reservation);
        log.info("Reservation: {} was done.",reservation.getId());
        return reservation;
    }

    /** Both at creation and at edit: the stay has at least one night. */
    private static void checkDates(ReservationDto reservationDto) {
        LocalDate from = reservationDto.getStartDate();
        LocalDate to = reservationDto.getEndDate();
        FieldErrors errors = new FieldErrors();
        if (from == null) {
            errors.add("startDate", "Start date is required.");
        }
        if (to == null) {
            errors.add("endDate", "End date is required.");
        } else if (from != null && !to.isAfter(from)) {
            errors.add("endDate", "End date must be later than start date.");
        } else if (to.getYear() > MAX_YEAR) {
            errors.add("endDate", "End date is too late.");
        }
        errors.throwIfAny();
    }

    private static void checkIfAccountIsActive(Account account) {
        if (account.getKeyStatus() != KeyStatus.Active) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The account is inactive.");
        }
    }

    private void checkIfStartDateIsNotInThePast(LocalDate from){
        if (from.isBefore(LocalDate.now())){
            FieldErrors errors = new FieldErrors();
            errors.add("startDate", "Start date cannot be in the past.");
            errors.throwIfAny();
        }
    }

    /** The house has to be locked already. */
    private void checkIfHouseIsAvailable(Long houseId, ReservationDto reservationDto, Long reservationId) {
        if (reservationRepository.isTaken(houseId, reservationDto.getStartDate(), reservationDto.getEndDate(), reservationId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The house is already reserved on these dates.");
        }
    }

    @Transactional
    public Reservation updateReservation(Long reservationId, ReservationDto reservationDto) {
        Reservation reservation = findReservation(reservationId);
        checkIfAccountIsActive(reservation.getAccount());
        checkDates(reservationDto);
        // A stay that has already started may still be changed, as long as its start date stays the same.
        if (!reservationDto.getStartDate().equals(reservation.getStartDate())) {
            checkIfStartDateIsNotInThePast(reservationDto.getStartDate());
        }
        // Older reservations were saved without their house, so there is nothing to compare them with.
        if (reservation.getHouse() != null) {
            Long houseId = reservation.getHouse().getId();
            houseRepository.findByIdForUpdate(houseId).orElseThrow(() -> notFound("House"));
            checkIfHouseIsAvailable(houseId, reservationDto, reservationId);
        }
        reservation.setTotalPrice(countTheTotalPrice(reservationDto.getStartDate(), reservationDto.getEndDate(),
                unitPrice(reservation)));
        reservation.setStartDate(reservationDto.getStartDate());
        reservation.setEndDate(reservationDto.getEndDate());
        log.info("Reservation: {} was updated.", reservation.getId());
        return reservation;
    }

    /** Older reservations were saved without their house, so their price per day comes from the old total. */
    private static long unitPrice(Reservation reservation) {
        if (reservation.getHouse() != null) {
            return unitPrice(reservation.getHouse());
        }
        long days = ChronoUnit.DAYS.between(reservation.getStartDate(), reservation.getEndDate());
        if (days == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The price of this reservation cannot be calculated.");
        }
        return reservation.getTotalPrice() / days;
    }

    /** Houses saved before their data was checked may have no price or a negative one. */
    private static long unitPrice(House house) {
        if (house.getUnitPrice() == null || house.getUnitPrice() < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The house has no valid price, so it cannot be reserved.");
        }
        return house.getUnitPrice();
    }

    @Transactional
    public void deleteReservation(Long reservationId) {
        reservationRepository.delete(findReservation(reservationId));
        log.info("Reservation: {} was deleted", reservationId);
    }

    public Reservation findReservation(Long reservationId) {
        return reservationRepository.findById(reservationId).orElseThrow(() -> notFound("Reservation"));
    }

    public ReservationDtoResponse mapEntityToDto(Reservation reservation) {
        return ReservationDtoResponse.builder()
                .id(reservation.getId())
                .startDate(reservation.getStartDate())
                .endDate(reservation.getEndDate())
                .totalPrice(reservation.getTotalPrice())
                .accountId(reservation.getAccount().getId())
                .houseId(reservation.getHouse() == null ? null : reservation.getHouse().getId())
                .houseName(reservation.getHouse() == null ? null : reservation.getHouse().getName())
                .nights(ChronoUnit.DAYS.between(reservation.getStartDate(), reservation.getEndDate()))
                .build();
    }

    public List<ReservationDtoResponse> mapEntityToDtoList(List<Reservation> reservationEntities) {
        return reservationEntities.stream()
                .map(this::mapEntityToDto)
                .collect(Collectors.toList());
    }

    private Long countTheTotalPrice (LocalDate from,LocalDate to, long unitPrice){
        long amountOfDays = ChronoUnit.DAYS.between(from,to);
        try {
            return Math.multiplyExact(amountOfDays, unitPrice);
        } catch (ArithmeticException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The total price is too large.");
        }
    }

    private static ResponseStatusException notFound(String what) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, what + " was not found.");
    }
}
