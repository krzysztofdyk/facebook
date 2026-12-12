package facebook.transfer;

import com.fasterxml.jackson.annotation.JsonIgnore;
import facebook.account.Account;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import java.time.LocalDate;
import java.time.LocalTime;

/** A completed money movement. Only the title can change, through TransferRepository.updateTitle. */
@Builder
@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    /** Minor units of the currency. */
    @Column(updatable = false)
    private Long amount;

    @Column(updatable = false)
    private String currency;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "from_account_id", updatable = false)
    private Account fromAccount;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "to_account_id", updatable = false)
    private Account toAccount;

    @Column(updatable = false)
    private LocalDate localDate;

    @Column(updatable = false)
    private LocalTime localTime;
}
