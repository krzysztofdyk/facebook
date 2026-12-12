package facebook.account;

import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * The update queries write only the columns they name and return the number of changed rows.
 * Saving a whole Account could overwrite a balance changed meanwhile by a transfer.
 */
@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByLogin(String login);

    boolean existsByLogin(String login);

    boolean existsByAccountRole(AccountRole accountRole);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.firstName = :firstName, a.lastName = :lastName, a.email = :email, a.city = :city WHERE a.id = :id")
    int updateProfile(Long id, String firstName, String lastName, String email, String city);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.accountRole = :role WHERE a.id = :id")
    int updateRole(Long id, AccountRole role);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.keyStatus = :status WHERE a.id = :id")
    int updateKeyStatus(Long id, KeyStatus status);

    /** Adds to the current database value. A withdrawal that would end below zero changes nothing. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Account a SET a.balance = a.balance + :amount WHERE a.id = :id AND (:amount > 0 OR a.balance + :amount >= 0)")
    int addToBalance(Long id, Long amount);
}
