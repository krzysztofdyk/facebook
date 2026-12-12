package facebook.account;

import facebook.access.AccountPrincipal;
import facebook.balance.BalanceOperationDtoResponse;
import facebook.balance.BalanceService;
import facebook.jwt.AuthenticationService;
import facebook.jwt.PasswordChangeRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;
    private final BalanceService balanceService;
    private final AuthenticationService authenticationService;

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasRole('ADMIN')")
    public List<AccountDtoResponse> getAllAccounts(@RequestParam(name = "isActive", required = false) Boolean isActive) {
        return accountService.getAllAccounts(isActive);
    }

    @GetMapping("/me")
    public AccountDtoResponse getCurrentAccount(@AuthenticationPrincipal AccountPrincipal principal) {
        return accountService.getAccount(principal.getUsername());
    }

    @GetMapping("/{accountLogin}")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnLogin(#accountLogin)")
    public AccountDtoResponse getAccount(@PathVariable(name = "accountLogin") String accountLogin) {
        return accountService.getAccount(accountLogin);
    }

    @GetMapping("/id/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public AccountDtoResponse getAccountById(@PathVariable Long accountId) {
        return accountService.getAccountById(accountId);
    }

    @GetMapping("/lookup")
    public AccountSummary lookup(@RequestParam String login) {
        return accountService.lookup(login);
    }

    @GetMapping("/{accountId}/balance-operations")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public List<BalanceOperationDtoResponse> getBalanceOperations(@PathVariable Long accountId) {
        return balanceService.findOperations(accountId);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AccountPrincipal principal, @RequestBody PasswordChangeRequest body,
                               HttpServletRequest request) {
        authenticationService.changePassword(principal, body, request.getRemoteAddr());
    }

    @PostMapping
    public AccountDtoResponse createAccount(@RequestBody AccountDto accountDto) {
        return accountService.createAccount(accountDto);
    }

    @PutMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public AccountDtoResponse updateAccount(@PathVariable Long accountId, @RequestBody AccountDto accountDto) {
        return accountService.updateAccount(accountId, accountDto);
    }

    @DeleteMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public AccountDtoResponse deleteAccount(@PathVariable Long accountId) {
        return accountService.deleteAccount(accountId);
    }
}
