package facebook.account;

import facebook.balance.BalanceService;
import facebook.balance.Money;
import facebook.email.EmailService;
import facebook.enums.AccountRole;
import facebook.enums.AccountStatus;
import facebook.enums.KeyStatus;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;


@AllArgsConstructor
@Service
@Slf4j
public class AccountService {

    // BCrypt uses only the first 72 bytes of a password.
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final BigDecimal OPENING_BALANCE = BigDecimal.valueOf(100);

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final BalanceService balanceService;

    @Transactional
    public void createAccount(AccountDto accountDto) {
        Account account = createAccountFromDto(accountDto);
        accountRepository.save(account);
        balanceService.recordOpening(account);
     /*   try {
            emailService.sendEmail("dyk.krzysztof@gmail.com", "Account for " + accountDto.getFirstName() + " " + accountDto.getLastName() + " was created.", "Your account was created.");
        } catch(Exception e){
            throw new RuntimeException("There was some problem with sending an email.");
        }*/
        log.info("Account with ID: {} was created.", account.getId());
    }

    private Account createAccountFromDto(AccountDto accountDto) {
        validatePassword(accountDto.getPassword());
        validateEmail(accountDto.getEmail());
        String currency = accountDto.getCurrency() == null ? Money.DEFAULT_CURRENCY : accountDto.getCurrency();
        return Account.builder()
                .login(accountDto.getLogin())
                .password(passwordEncoder.encode(accountDto.getPassword()))
                .keyStatus(KeyStatus.Active)
                .firstName(accountDto.getFirstName())
                .lastName(accountDto.getLastName())
                .email(accountDto.getEmail())
                .city(accountDto.getCity())
                .accountStatus(AccountStatus.Candidate)
                .accountRole(AccountRole.Technican)
                .available(true)
                .balance(Money.toMinor(OPENING_BALANCE, currency))
                .currency(currency)
                .build();
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is required.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is too long.");
        }
    }

    public void validateEmail(String email) {
        List<Account> accounts = accountRepository.findAll();
        List<String> emails = accounts.stream().map(Account::getEmail).collect(Collectors.toList());
        for (String existingEmail : emails) {
            if (email.equals(existingEmail)) {
                throw new IllegalArgumentException("Email validation: email with name already exists in database.");
            }
        }
        String regex = "^[A-Za-z0-9+_.-]+@(.+)$";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(email);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Email validation: failed.");
        }
    }

    public List<AccountDtoResponse> getAllAccounts(Boolean isActive) {
        List<Account> accounts = accountRepository.findAll();
        if (isActive.equals(true)) {
            log.info("Active accounts were shown.");
            List<Account> activeAccounts = accounts.stream()
                    .filter(account -> account.getKeyStatus().equals(KeyStatus.Active))
                    .collect(Collectors.toList());
            return accountMapper.mapToAccountDtoResponseList(activeAccounts);
        } else if (isActive == null || isActive.equals(false)) {
            log.info("Active and inactive accounts were shown.");
            return accountMapper.mapToAccountDtoResponseList(accounts);
        }
        return null;
    }

    private Boolean isActive(Account account) {
        return account.getKeyStatus().equals(KeyStatus.Active);
    }

    public AccountDtoResponse getAccount(String login) {
        Account account = accountRepository.findByLogin(login)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found."));
        if (login.equals(account.getLogin())) {
            log.info("Account with ID: {} was shown.", login);
        }
        return accountMapper.mapToAccountDtoResponse(account);
    }

    public Account getAccountEntity(Long accountId) {
        return accountRepository.getById(accountId);
    }

    @Transactional
    public void updateAccount(Long accountId, AccountDto accountDto) {
        if (accountDto.getFirstName() == null || accountDto.getLastName() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "First and last name are required.");
        }
        int updated = accountRepository.updateProfile(accountId, accountDto.getFirstName(), accountDto.getLastName(),
                accountDto.getEmail(), accountDto.getCity());
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found.");
        }
        log.info("Account with ID: {} was updated.", accountId);
    }

    public void deleteAccount(Long accountId) {
        Account account = accountRepository.getById(accountId);
        //accountRepository.delete(account);
        account.setKeyStatus(KeyStatus.Inactive);
        log.info("Account with ID: {} was inactivated.", accountId);
    }
}
