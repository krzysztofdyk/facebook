package facebook.admin;

import facebook.access.AccessService;
import facebook.account.Account;
import facebook.account.AccountRepository;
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
    private final AccessService accessService;

    public void updateRole(Long id, AccountRole accountRole) {
        if (accessService.isOwnAccount(id) && accountRole != AccountRole.Admin) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot revoke their own role.");
        }
        if (accountRepository.updateRole(id, accountRole) == 0) {
            throw accountNotFound();
        }
        log.info("Account {} changed the role of account {} to {}.", currentId(), id, accountRole);
    }

    public void changeActiveStatus(Long id) {
        if (accessService.isOwnAccount(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot deactivate themselves.");
        }
        Account account = accountRepository.findById(id).orElseThrow(AdminService::accountNotFound);
        KeyStatus status = account.getKeyStatus() == KeyStatus.Active ? KeyStatus.Inactive : KeyStatus.Active;
        accountRepository.updateKeyStatus(id, status);
        log.info("Account {} changed the status of account {} to {}.", currentId(), id, status);
    }

    public void addMoney(Long accountId, MoneyDto moneyDto) {
        Long money = moneyDto.getMoney();
        if (money == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Money is required.");
        }
        if (accountRepository.addToBalance(accountId, money) == 0) {
            if (!accountRepository.existsById(accountId)) {
                throw accountNotFound();
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Balance cannot drop below zero.");
        }
        log.info("Account {} changed the balance of account {} by {}.", currentId(), accountId, money);
    }

    private Long currentId() {
        return accessService.currentAccount().getAccountId();
    }

    private static ResponseStatusException accountNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found.");
    }
}
