package facebook.admin;

import facebook.access.AccessService;
import facebook.account.Account;
import facebook.account.AccountDtoResponse;
import facebook.account.AccountMapper;
import facebook.account.AccountRepository;
import facebook.balance.BalanceOperationType;
import facebook.balance.BalanceService;
import facebook.balance.InvalidMoneyException;
import facebook.balance.Money;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AdminService {

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final AccessService accessService;
    private final BalanceService balanceService;

    public AccountDtoResponse updateRole(Long id, AccountRole accountRole) {
        if (accessService.isOwnAccount(id) && accountRole != AccountRole.Admin) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot revoke their own role.");
        }
        if (accountRepository.updateRole(id, accountRole) == 0) {
            throw accountNotFound();
        }
        log.info("Account {} changed the role of account {} to {}.", currentId(), id, accountRole);
        return load(id);
    }

    public AccountDtoResponse changeActiveStatus(Long id) {
        if (accessService.isOwnAccount(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot deactivate themselves.");
        }
        Account account = accountRepository.findByIdForUpdate(id).orElseThrow(AdminService::accountNotFound);
        KeyStatus status = account.getKeyStatus() == KeyStatus.Active ? KeyStatus.Inactive : KeyStatus.Active;
        accountRepository.updateKeyStatus(id, status);
        log.info("Account {} changed the status of account {} to {}.", currentId(), id, status);
        return load(id);
    }

    /** Unlike the switch above, repeating this request does not undo it. */
    public AccountDtoResponse setStatus(Long id, KeyStatus status) {
        if (accessService.isOwnAccount(id) && status != KeyStatus.Active) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot deactivate themselves.");
        }
        if (accountRepository.updateKeyStatus(id, status) == 0) {
            throw accountNotFound();
        }
        log.info("Account {} set the status of account {} to {}.", currentId(), id, status);
        return load(id);
    }

    public AccountDtoResponse addMoney(Long accountId, MoneyDto moneyDto) {
        Account account = accountRepository.findByIdForUpdate(accountId).orElseThrow(AdminService::accountNotFound);
        long amount = Money.toMinor(moneyDto.getMoney(), account.getCurrency());
        if (amount == 0) {
            throw new InvalidMoneyException("Amount cannot be zero.");
        }
        if (!balanceService.change(accountId, account.getCurrency(), amount, BalanceOperationType.ADMIN_ADJUSTMENT,
                null, currentId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Balance cannot drop below zero.");
        }
        log.info("Account {} adjusted the balance of account {}.", currentId(), accountId);
        return load(accountId);
    }

    private AccountDtoResponse load(Long id) {
        return accountMapper.mapToAccountDtoResponse(accountRepository.findById(id).orElseThrow(AdminService::accountNotFound));
    }

    private Long currentId() {
        return accessService.currentAccount().getAccountId();
    }

    private static ResponseStatusException accountNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found.");
    }
}
