package facebook.admin;

import facebook.account.AccountDtoResponse;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/accounts/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administration")
public class AdminController {

    private final AdminService adminService;

    @PutMapping("/{accountId}/role")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Set a role", description = "The body is one JSON text, for example `\"HR\"`.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 409, message = "Administrators cannot revoke their own role.")
    public AccountDtoResponse updateRole(@PathVariable Long accountId, @RequestBody AccountRole accountRole){
        return adminService.updateRole(accountId, accountRole);
    }

    @PutMapping("{accountId}/status")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Switch the status", description = "Active becomes Inactive and the other way round, so a repeated request undoes the change. Prefer the address with the status.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 409, message = "Administrators cannot deactivate themselves.")
    public AccountDtoResponse changeKeyStatus(@PathVariable Long accountId){
        return adminService.changeActiveStatus(accountId);
    }

    @PutMapping("/{accountId}/status/{status}")
    @Operation(summary = "Set a given status", description = "Safe to repeat.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 409, message = "Administrators cannot deactivate themselves.")
    public AccountDtoResponse setStatus(@PathVariable Long accountId, @PathVariable KeyStatus status) {
        return adminService.setStatus(accountId, status);
    }

    @PutMapping("/{accountId}/balance")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Correct a balance", description = "Adds the amount to the balance; a negative amount lowers it. The change is saved in the balance history.")
    @ErrorResponse(code = 400, message = "Amount cannot be zero.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 409, message = "Balance cannot drop below zero.")
    public AccountDtoResponse addMoney(@PathVariable Long accountId, @RequestBody MoneyDto moneyDto){
        return adminService.addMoney(accountId,moneyDto);
    }
}
