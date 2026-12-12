package facebook.account;

import facebook.access.AccessService;
import facebook.balance.InvalidMoneyException;
import facebook.balance.Money;
import facebook.email.EmailService;
import facebook.enums.AccountRole;
import facebook.enums.AccountStatus;
import facebook.enums.KeyStatus;
import facebook.exeptions.FieldErrors;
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

    private static final int MIN_PASSWORD_LENGTH = 8;
    // BCrypt uses only the first 72 bytes of a password.
    private static final int MAX_PASSWORD_BYTES = 72;
    // The login is a part of URLs such as /api/accounts/{login}.
    private static final Pattern LOGIN_PATTERN = Pattern.compile("[\\p{L}\\p{N}._@+-]{3,100}");
    private static final Set<String> RESERVED_LOGINS = Set.of("me", "xlsx", "admin", "lookup");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@([^@\\s\\p{Cntrl}]+)$");
    private static final String INVALID_EMAIL = "Email is not valid.";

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
        String currency = accountDto.getCurrency() == null ? Money.DEFAULT_CURRENCY : accountDto.getCurrency();
        FieldErrors errors = new FieldErrors();
        checkLogin(errors, accountDto.getLogin());
        checkPassword(errors, "password", accountDto.getPassword());
        checkNames(errors, accountDto);
        if (!isValidEmail(accountDto.getEmail())) {
            errors.add("email", INVALID_EMAIL);
        }
        errors.checkText("city", "City", accountDto.getCity());
        checkCurrency(errors, currency);
        errors.throwIfAny();
        if (accountRepository.existsByLoginIgnoreCase(accountDto.getLogin())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Login is already taken.");
        }
        validateEmail(accountDto.getEmail());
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

    /** Applies only to new passwords; accounts with shorter ones can still log in. */
    public static void checkPassword(FieldErrors errors, String field, String password) {
        if (password == null || password.isBlank()) {
            errors.add(field, "Password is required.");
        } else if (password.codePointCount(0, password.length()) < MIN_PASSWORD_LENGTH) {
            errors.add(field, "Password must have at least " + MIN_PASSWORD_LENGTH + " characters.");
        } else if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            errors.add(field, "Password is too long.");
        }
    }

    private static void checkNames(FieldErrors errors, AccountDto accountDto) {
        errors.checkRequiredText("firstName", "First name", accountDto.getFirstName());
        errors.checkRequiredText("lastName", "Last name", accountDto.getLastName());
    }

    private static void checkLogin(FieldErrors errors, String login) {
        if (login == null || !LOGIN_PATTERN.matcher(login).matches()
                || RESERVED_LOGINS.contains(login.toLowerCase(Locale.ROOT))) {
            errors.add("login", "Login is not allowed.");
        }
    }

    private static void checkCurrency(FieldErrors errors, String currency) {
        try {
            Money.requireCurrency(currency);
        } catch (InvalidMoneyException e) {
            errors.add("currency", e.getMessage());
        }
    }

    public void validateEmail(String email) {
        if (!isValidEmail(email)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_EMAIL);
        }
        if (accountRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already taken.");
        }
    }

    private static boolean isValidEmail(String email) {
        return email != null && email.length() <= 255 && EMAIL_PATTERN.matcher(email).matches();
    }

    /** Emails are stored in lower case, so the unique constraint also covers different letter case. */
    public static String normalizeEmail(String email) {
        return email == null ? null : email.toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public List<AccountDtoResponse> getAllAccounts(Boolean isActive) {
        List<Account> accounts = accountRepository.findAll();
        if (isActive != null) {
            KeyStatus wanted = isActive ? KeyStatus.Active : KeyStatus.Inactive;
            accounts = accounts.stream().filter(account -> account.getKeyStatus() == wanted).collect(Collectors.toList());
        }
        log.info("Accounts were shown, filter isActive: {}.", isActive);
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

    @Transactional(readOnly = true)
    public AccountDtoResponse getAccountById(Long accountId) {
        return accountMapper.mapToAccountDtoResponse(accountRepository.findById(accountId).orElseThrow(AccountService::notFound));
    }

    /** For choosing the receiver of a transfer. Only the exact login and only active accounts, so people cannot be browsed. */
    @Transactional(readOnly = true)
    public AccountSummary lookup(String login) {
        return accountRepository.findByLogin(login)
                .filter(account -> account.getKeyStatus() == KeyStatus.Active)
                .map(AccountSummary::of)
                .orElseThrow(AccountService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found.");
    }

    /**
     * Changes only names, email and city; anything else in the request is ignored. A missing (or
     * null) email or city stays as it was, and an empty city clears it. Email cannot be cleared.
     */
    @Transactional
    public AccountDtoResponse updateAccount(Long accountId, AccountDto accountDto) {
        String email = accountDto.getEmail();
        String city = accountDto.getCity();
        FieldErrors errors = new FieldErrors();
        checkNames(errors, accountDto);
        if (email != null && !isValidEmail(email)) {
            errors.add("email", INVALID_EMAIL);
        }
        errors.checkText("city", "City", city);
        errors.throwIfAny();
        if (email != null && accountRepository.existsByEmailIgnoreCaseAndIdNot(email, accountId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already taken.");
        }
        if (accountRepository.updateNames(accountId, accountDto.getFirstName(), accountDto.getLastName()) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account was not found.");
        }
        if (email != null) {
            accountRepository.updateEmail(accountId, normalizeEmail(email));
        }
        if (city != null) {
            accountRepository.updateCity(accountId, city.isBlank() ? null : city);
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
