package facebook.reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation,Long> {
    List<Reservation> findAllByAccount_Id(Long accountId);

    boolean existsByIdAndAccount_Id(Long id, Long accountId);
}
