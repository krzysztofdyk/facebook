package facebook.house;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import javax.persistence.LockModeType;
import java.util.Optional;

@Repository
public interface HouseRepository extends JpaRepository<House,Long> {

    /** Locks the row until the end of the transaction, so reservations of one house are checked one by one. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM House h WHERE h.id = :id")
    Optional<House> findByIdForUpdate(Long id);
}
