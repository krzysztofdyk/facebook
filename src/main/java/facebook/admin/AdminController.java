package facebook.admin;

import facebook.account.AccountDtoResponse;
import facebook.enums.AccountRole;
import facebook.enums.KeyStatus;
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
public class AdminController {

    private final AdminService adminService;

    @PutMapping("/{accountId}/role")
    @ResponseStatus(HttpStatus.OK)
    public AccountDtoResponse updateRole(@PathVariable Long accountId, @RequestBody AccountRole accountRole){
        return adminService.updateRole(accountId, accountRole);
    }

    @PutMapping("{accountId}/status")
    @ResponseStatus(HttpStatus.OK)
    public AccountDtoResponse changeKeyStatus(@PathVariable Long accountId){
        return adminService.changeActiveStatus(accountId);
    }

    @PutMapping("/{accountId}/status/{status}")
    public AccountDtoResponse setStatus(@PathVariable Long accountId, @PathVariable KeyStatus status) {
        return adminService.setStatus(accountId, status);
    }

    @PutMapping("/{accountId}/balance")
    @ResponseStatus(HttpStatus.OK)
    public AccountDtoResponse addMoney(@PathVariable Long accountId, @RequestBody MoneyDto moneyDto){
        return adminService.addMoney(accountId,moneyDto);
    }
}
