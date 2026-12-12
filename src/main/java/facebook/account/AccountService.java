package facebook.account;

import facebook.access.AccessService;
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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;


@AllArgsConstructor
@Service
@Slf4j
public class AccountService {

    // BCrypt uses only the first 72 bytes of a password.
    private static final int MAX_PASSWORD_BYTES = 72;
    // The login is a part of URLs such as /api/accounts/{login}.
    private static final Pattern LOGIN_PATTERN = Pattern.compile("[\\p{L}\\p{N}._@+-]{3,100}");
    private static final Set<String> RESERVED_LOGINS = Set.of("me", "xlsx", "admin");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@([^@\\s]+)$");

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final AccessService accessService;

    @Transactional
    public AccountDtoResponse createAccount(AccountDto accountDto) {
        Account account = createAccountFromDto(accountDto);
        // Flushed at once: if a parallel request took the login or email, the unique constraint answers 409.
        accountRepository.saveAndFlush(account);
     /*   try {
            emailService.sendEmail("dyk.krzysztof@gmail.com", "Account for " + accountDto.getFirstName() + " " + accountDto.getLastName() + " was created.", "Your account was created.");
        } catch(Exception e){
            throw new RuntimeException("There was some problem with sending an email.");
        }*/
        log.info("Account with ID: {} was created.", account.getId());
        return accountMapper.mapToAccountDtoResponse(account);
    }

    private Account createAccountFromDto(AccountDto accountDto) {
        validatePassword(accountDto.getPassword());
        validateNames(accountDto);
        validateLogin(accountDto.getLogin());
        validateEmail(accountDto.getEmail());
        String currency = accountDto.getCurrency() == null ? Money.DEFAULT_CURRENCY : accountDto.getCurrency();
        Money.requireCurrency(currency);
        return Account.builder()
                .login(accountDto.getLogin())
                .password(passwordEncoder.encode(accountDto.getPassword()))
                .keyStatus(KeyStatus.Active)
                .firstName(accountDto.getFirstName())
                .lastName(accountDto.getLastName())
                .email(normalizeEmail(accountDto.getEmail()))
                .city(accountDto.getCity())
                .accountStatus(AccountStatus.Candidate)
                .accountRole(AccountRole.Technican)
                .available(true)
                .balance(0L)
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

    private static void validateNames(AccountDto accountDto) {
        if (accountDto.getFirstName() == null || accountDto.getLastName() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "First and last name are required.");
        }
    }

    private void validateLogin(String login) {
        if (login == null || !LOGIN_PATTERN.matcher(login).matches()
                || RESERVED_LOGINS.contains(login.toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Login is not allowed.");
        }
        if (accountRepository.existsByLoginIgnoreCase(login)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Login is already taken.");
        }
    }

    public void validateEmail(String email) {
        validateEmailFormat(email);
        if (accountRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already taken.");
        }
    }

    private static void validateEmailFormat(String email) {
        if (email == null || email.length() > 255 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is not valid.");
        }
    }

    /** Emails are stored in lower case, so the unique constraint also covers different letter case. */
    public static String normalizeEmail(String email) {
        return email == null ? null : email.toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public List<AccountDtoResponse> getAllAccounts(Boolean isActive) {
        List<Account> accounts = accountRepository.findAll();
        if (Boolean.TRUE.equals(isActive)) {
            log.info("Active accounts were shown.");
            List<Account> activeAccounts = accounts.stream()
                    .filter(account -> account.getKeyStatus().equals(KeyStatus.Active))
                    .collect(Collectors.toList());
            return accountMapper.mapToAccountDtoResponseList(activeAccounts);
        }
        log.info("Active and inactive accounts were shown.");
        return accountMapper.mapToAccountDtoResponseList(accounts);
    }

    @Transactional(readOnly = true)
    public AccountDtoResponse getAccount(String login) {
        Account account = accountRepository.findByLogin(login)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found."));
        if (login.equals(account.getLogin())) {
            log.info("Account with ID: {} was shown.", login);
        }
        return accountMapper.mapToAccountDtoResponse(account);
    }

    @Transactional
    public AccountDtoResponse updateAccount(Long accountId, AccountDto accountDto) {
        validateNames(accountDto);
        if (accountDto.getEmail() != null) {
            validateEmailFormat(accountDto.getEmail());
            if (accountRepository.existsByEmailIgnoreCaseAndIdNot(accountDto.getEmail(), accountId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already taken.");
            }
        }
        int updated = accountRepository.updateProfile(accountId, accountDto.getFirstName(), accountDto.getLastName(),
                normalizeEmail(accountDto.getEmail()), accountDto.getCity());
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found.");
        }
        log.info("Account with ID: {} was updated.", accountId);
        return load(accountId);
    }

    /** Accounts are only deactivated, because transfers must keep pointing to them. */
    @Transactional
    public AccountDtoResponse deleteAccount(Long accountId) {
        if (accessService.isAdmin() && accessService.isOwnAccount(accountId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Administrators cannot deactivate themselves.");
        }
        if (accountRepository.updateKeyStatus(accountId, KeyStatus.Inactive) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found.");
        }
        log.info("Account with ID: {} was inactivated.", accountId);
        return load(accountId);
    }

    private AccountDtoResponse load(Long accountId) {
        return accountMapper.mapToAccountDtoResponse(accountRepository.findById(accountId).orElseThrow());
    }
}
