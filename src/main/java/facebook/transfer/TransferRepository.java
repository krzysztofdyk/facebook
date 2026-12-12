package facebook.transfer;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TransferRepository extends JpaRepository<Transfer, Long> {

    @Query("SELECT t FROM Transfer t WHERE t.fromAccount.id = :accountId OR t.toAccount.id = :accountId ORDER BY t.id")
    List<Transfer> findAllByParty(Long accountId);

    @Query("SELECT new facebook.transfer.CurrencyTotal(t.currency, SUM(t.amount), COUNT(t)) FROM Transfer t "
            + "GROUP BY t.currency ORDER BY t.currency")
    List<CurrencyTotal> sumByCurrency();

    @Query("SELECT new facebook.transfer.CurrencyTotal(t.currency, SUM(t.amount), COUNT(t)) FROM Transfer t "
            + "WHERE t.fromAccount.id = :accountId OR t.toAccount.id = :accountId GROUP BY t.currency ORDER BY t.currency")
    List<CurrencyTotal> sumByCurrencyForParty(Long accountId);

    @Query("SELECT count(t) > 0 FROM Transfer t WHERE t.id = :id AND (t.fromAccount.id = :accountId OR t.toAccount.id = :accountId)")
    boolean existsByIdAndParty(Long id, Long accountId);

    boolean existsByIdAndFromAccount_Id(Long id, Long accountId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Transfer t SET t.title = :title WHERE t.id = :id")
    int updateTitle(Long id, String title);
}
