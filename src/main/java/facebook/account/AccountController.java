package facebook.account;

import facebook.access.AccountPrincipal;
import facebook.balance.BalanceOperationDtoResponse;
import facebook.balance.BalanceService;
import facebook.jwt.AuthenticationService;
import facebook.jwt.PasswordChangeRequest;
import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;
    private final BalanceService balanceService;
    private final AuthenticationService authenticationService;

    @GetMapping
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List accounts")
    public List<AccountDtoResponse> getAllAccounts(@RequestParam(name = "isActive", required = false) Boolean isActive) {
        return accountService.getAllAccounts(isActive);
    }

    @GetMapping("/me")
    @Operation(summary = "Get my account", description = "The account the token belongs to.")
    public AccountDtoResponse getCurrentAccount(@AuthenticationPrincipal AccountPrincipal principal) {
        return accountService.getAccount(principal.getUsername());
    }

    @GetMapping("/{accountLogin}")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnLogin(#accountLogin)")
    @Operation(summary = "Get an account by login")
    @ErrorResponse(code = 404, message = "Account was not found.")
    public AccountDtoResponse getAccount(@PathVariable(name = "accountLogin") String accountLogin) {
        return accountService.getAccount(accountLogin);
    }

    @GetMapping("/id/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @Operation(summary = "Get an account by id")
    @ErrorResponse(code = 404, message = "Account was not found.")
    public AccountDtoResponse getAccountById(@PathVariable Long accountId) {
        return accountService.getAccountById(accountId);
    }

    @GetMapping("/lookup")
    @Operation(summary = "Find the receiver of a transfer", description = "Only an exact login of an active account is found. Shows no balance or email.")
    @ErrorResponse(code = 400, message = "Required request parameter 'login' for method parameter type String is not present")
    @ErrorResponse(code = 404, message = "Account was not found.")
    public AccountSummary lookup(@RequestParam String login) {
        return accountService.lookup(login);
    }

    @GetMapping("/{accountId}/balance-operations")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @Operation(summary = "Balance history", description = "Every change of the balance, oldest first.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    public List<BalanceOperationDtoResponse> getBalanceOperations(@PathVariable Long accountId) {
        return balanceService.findOperations(accountId);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change my password", description = "Wrong current passwords are limited like failed logins. Tokens given earlier keep working until they expire.")
    @ErrorResponse(code = 400, message = "Current password is wrong.", field = "currentPassword")
    @ErrorResponse(code = 400, message = "Password must have at least 8 characters.", field = "newPassword")
    @ErrorResponse(code = 429, message = "Too many failed login attempts.")
    public void changePassword(@AuthenticationPrincipal AccountPrincipal principal, @RequestBody PasswordChangeRequest body,
                               HttpServletRequest request) {
        authenticationService.changePassword(principal, body, request.getRemoteAddr());
    }

    @PostMapping
    @Operation(summary = "Register", description = "The new account is active, has the role Technican and a balance of zero.")
    @SecurityRequirements
    @ErrorResponse(code = 400, message = "Email is not valid.", field = "email")
    @ErrorResponse(code = 400, message = "Password must have at least 8 characters.", field = "password")
    @ErrorResponse(code = 409, message = "Login is already taken.")
    @ErrorResponse(code = 409, message = "Email is already taken.")
    public AccountDtoResponse createAccount(@RequestBody AccountDto accountDto) {
        return accountService.createAccount(accountDto);
    }

    @PutMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @Operation(summary = "Edit a profile", description = "Changes names, email and city only; login, password and currency are ignored. "
            + "A missing email or city stays as it was. An empty city clears it.")
    @ErrorResponse(code = 400, message = "First name is required.", field = "firstName")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 409, message = "Email is already taken.")
    public AccountDtoResponse updateAccount(@PathVariable Long accountId, @RequestBody AccountDto accountDto) {
        return accountService.updateAccount(accountId, accountDto);
    }

    @DeleteMapping("/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @Operation(summary = "Deactivate an account", description = "The account is not removed, because transfers point to it. It cannot log in, and its tokens stop working.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 409, message = "Administrators cannot deactivate themselves.")
    public AccountDtoResponse deleteAccount(@PathVariable Long accountId) {
        return accountService.deleteAccount(accountId);
    }
}
