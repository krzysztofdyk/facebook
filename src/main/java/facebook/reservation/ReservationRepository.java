package facebook.reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation,Long> {
    List<Reservation> findAllByAccount_Id(Long accountId);

    /** The end date is the day of departure, so another stay may start on it. Pass 0 as ignoredId for a new reservation. */
    @Query("SELECT COUNT(r) > 0 FROM Reservation r WHERE r.house.id = :houseId AND r.id <> :ignoredId "
            + "AND r.startDate < :endDate AND r.endDate > :startDate")
    boolean isTaken(Long houseId, LocalDate startDate, LocalDate endDate, Long ignoredId);

    @Query("SELECT new facebook.reservation.ReservedDates(r.startDate, r.endDate) FROM Reservation r "
            + "WHERE r.house.id = :houseId AND r.endDate > :after ORDER BY r.startDate")
    List<ReservedDates> findReservedDates(Long houseId, LocalDate after);

    boolean existsByHouse_Id(Long houseId);

    boolean existsByIdAndAccount_Id(Long id, Long accountId);
}
