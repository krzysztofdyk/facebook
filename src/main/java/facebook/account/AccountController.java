package facebook.account;

import facebook.access.AccountPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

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

    @PostMapping
    public HttpStatus createAccount(@RequestBody AccountDto accountDto) {
        accountService.createAccount(accountDto);
        return HttpStatus.CREATED;
    }

    @PutMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public HttpStatus updateAccount(@PathVariable Long accountId, @RequestBody AccountDto accountDto) {
        accountService.updateAccount(accountId, accountDto);
        return HttpStatus.ACCEPTED;
    }

    @DeleteMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public HttpStatus deleteAccount(@PathVariable Long accountId) {
        accountService.deleteAccount(accountId);
        return HttpStatus.NO_CONTENT;
    }
}
