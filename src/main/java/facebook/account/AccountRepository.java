package facebook.account;

import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import javax.persistence.LockModeType;
import java.util.Optional;

/**
 * The update queries write only the columns they name and return the number of changed rows.
 * Saving a whole Account could overwrite a balance changed meanwhile by a transfer.
 */
@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByLogin(String login);

    boolean existsByLoginIgnoreCase(String login);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    boolean existsByAccountRole(AccountRole accountRole);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.firstName = :firstName, a.lastName = :lastName WHERE a.id = :id")
    int updateNames(Long id, String firstName, String lastName);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.email = :email WHERE a.id = :id")
    int updateEmail(Long id, String email);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.city = :city WHERE a.id = :id")
    int updateCity(Long id, String city);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.password = :password WHERE a.id = :id")
    int updatePassword(Long id, String password);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.accountRole = :role WHERE a.id = :id")
    int updateRole(Long id, AccountRole role);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.keyStatus = :status WHERE a.id = :id")
    int updateKeyStatus(Long id, KeyStatus status);

    /**
     * Use only through BalanceService. Adds to the current database value; a withdrawal that would
     * end below zero changes nothing.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.balance = COALESCE(a.balance, 0) + :amount WHERE a.id = :id AND (:amount > 0 OR COALESCE(a.balance, 0) + :amount >= 0)")
    int addToBalance(Long id, Long amount);

    @Query("SELECT a.balance FROM Account a WHERE a.id = :id")
    Long findBalance(Long id);

    /** Locks the row until the end of the transaction. Lock several accounts in ascending id order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :id")
    Optional<Account> findByIdForUpdate(Long id);
}
