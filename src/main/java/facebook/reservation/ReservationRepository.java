package facebook.reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation,Long> {
    // Accounts are loaded with their image, which PostgreSQL reads only inside a transaction.
    @Transactional(readOnly = true)
    List<Reservation> findAllByAccount_Id(Long accountId);

    boolean existsByIdAndAccount_Id(Long id, Long accountId);
}
