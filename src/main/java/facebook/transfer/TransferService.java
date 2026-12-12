package facebook.transfer;

import facebook.access.AccessService;
import facebook.account.Account;
import facebook.account.AccountRepository;
import facebook.account.AccountSummary;
import facebook.balance.BalanceOperationType;
import facebook.balance.BalanceService;
import facebook.balance.Money;
import facebook.enums.KeyStatus;
import facebook.exeptions.TransferException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransferService {

    private static final int MAX_TITLE_LENGTH = 255;
    private static final Pattern KEY_PATTERN = Pattern.compile("[A-Za-z0-9_-]{8,100}");

    private final TransferRepository transferRepository;
    private final TransferIdempotencyRepository idempotencyRepository;
    private final AccountRepository accountRepository;
    private final BalanceService balanceService;
    private final AccessService accessService;

    public List<TransferDtoResponse> findAllTransfers(String currencyName) {
        return visibleTransfers().stream()
                .filter(transfer -> currencyName == null || currencyName.equals(transfer.getCurrency()))
                .map(this::mapToDto)
                .collect(Collectors.toUnmodifiableList());
    }

    public TransferDtoResponse findTransferById(Long transferId) {
        return mapToDto(getTransfer(transferId));
    }

    /**
     * Balances, the transfer and its balance operations are saved together or not at all. Both
     * accounts stay locked until the end, always in id order so that opposite transfers cannot deadlock.
     * The sender lock also makes parallel requests with one idempotency key wait for each other.
     */
    @Transactional
    public TransferResult createTransfer(Long senderId, String idempotencyKey, TransferDtoRequest request) {
        if (idempotencyKey == null || !KEY_PATTERN.matcher(idempotencyKey).matches()) {
            throw badRequest("Idempotency-Key header is required: 8 to 100 letters, digits, '-' or '_', for example a UUID.");
        }
        Long receiverId = request.getToAccountId();
        if (receiverId == null) {
            throw badRequest("Receiver is required.");
        }
        if (receiverId.equals(senderId)) {
            throw badRequest("Sender and receiver must be different accounts.");
        }
        checkTitle(request.getTitle());
        long amount = positiveAmount(request);

        boolean senderFirst = senderId < receiverId;
        Account first = lock(senderFirst ? senderId : receiverId);
        Account second = lock(senderFirst ? receiverId : senderId);
        Account sender = senderFirst ? first : second;
        Account receiver = senderFirst ? second : first;
        String requestHash = hash(receiverId, amount, request);
        Optional<TransferIdempotency> earlier = idempotencyRepository.findByAccountIdAndIdempotencyKey(senderId, idempotencyKey);
        if (earlier.isPresent()) {
            return replay(earlier.get(), requestHash);
        }
        checkActive(sender, "Sender is inactive.");
        checkActive(receiver, "Receiver is inactive.");
        checkCurrency(request.getCurrency(), sender, receiver);

        Transfer transfer = transferRepository.save(Transfer.builder()
                .title(request.getTitle())
                .amount(amount)
                .currency(request.getCurrency())
                .fromAccount(sender)
                .toAccount(receiver)
                .localDate(LocalDate.now())
                .localTime(LocalTime.now())
                .build());
        if (!balanceService.change(senderId, transfer.getCurrency(), -amount, BalanceOperationType.TRANSFER_OUT,
                transfer.getId(), senderId)) {
            throw new TransferException("Insufficient balance.", HttpStatus.CONFLICT);
        }
        balanceService.change(receiverId, transfer.getCurrency(), amount, BalanceOperationType.TRANSFER_IN,
                transfer.getId(), senderId);
        idempotencyRepository.save(TransferIdempotency.builder()
                .accountId(senderId).idempotencyKey(idempotencyKey).requestHash(requestHash)
                .transferId(transfer.getId()).createdAt(Instant.now()).build());
        log.info("New transfer with ID: {} was created", transfer.getId());
        return new TransferResult(mapToDto(transfer), false);
    }

    private TransferResult replay(TransferIdempotency earlier, String requestHash) {
        if (!earlier.getRequestHash().equals(requestHash)) {
            throw new TransferException("This Idempotency-Key was already used for a different transfer.", HttpStatus.CONFLICT);
        }
        log.info("Transfer with ID: {} was requested again with the same key.", earlier.getTransferId());
        return new TransferResult(findTransferById(earlier.getTransferId()), true);
    }

    @Transactional
    public TransferDtoResponse updateTitle(Long transferId, TransferTitleRequest request) {
        if (!request.getForbiddenFields().isEmpty()) {
            throw new TransferException("Only the title of a transfer can be changed.", HttpStatus.CONFLICT);
        }
        if (request.getTitle() == null || request.getTitle().isBlank()) {
            throw badRequest("Title is required.");
        }
        checkTitle(request.getTitle());
        transferRepository.updateTitle(transferId, request.getTitle());
        log.info("Title of transfer with ID: {} was updated.", transferId);
        return findTransferById(transferId);
    }

    /** Adds up amounts regardless of currency, as before; use the per-currency sum for real totals. */
    public BigDecimal sumTransfers() {
        return sum(null);
    }

    public BigDecimal sumTransfersByCurrency(String currencyName) {
        return sum(currencyName);
    }

    /** Every currency separately; covers the same transfers as the list. */
    public List<CurrencySummary> summary() {
        List<CurrencyTotal> totals = accessService.isAdmin()
                ? transferRepository.sumByCurrency()
                : transferRepository.sumByCurrencyForParty(accessService.currentAccount().getAccountId());
        return totals.stream().map(CurrencySummary::of).collect(Collectors.toList());
    }

    public Set<String> typeOfCurrency() {
        return visibleTransfers().stream()
                .map(Transfer::getCurrency)
                .collect(Collectors.toSet());
    }

    /** Administrators see all transfers, other users only those they sent or received. */
    private List<Transfer> visibleTransfers() {
        return accessService.isAdmin()
                ? transferRepository.findAll()
                : transferRepository.findAllByParty(accessService.currentAccount().getAccountId());
    }

    private BigDecimal sum(String currencyName) {
        return findAllTransfers(currencyName).stream()
                .map(TransferDtoResponse::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Transfer getTransfer(Long transferId) {
        return transferRepository.findById(transferId)
                .orElseThrow(() -> new TransferException("Transfer was not found.", HttpStatus.NOT_FOUND));
    }

    private Account lock(Long accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new TransferException("Account was not found.", HttpStatus.NOT_FOUND));
    }

    /** The title goes last, so its content cannot imitate the other fields. */
    private static String hash(Long receiverId, long amount, TransferDtoRequest request) {
        String content = receiverId + "|" + amount + "|" + request.getCurrency() + "|"
                + (request.getTitle() == null ? "" : "t" + request.getTitle());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return String.format("%064x", new BigInteger(1, digest));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long positiveAmount(TransferDtoRequest request) {
        BigDecimal amount = request.getAmount();
        if (amount != null && amount.signum() <= 0) {
            throw badRequest("Amount must be positive.");
        }
        return Money.toMinor(amount, request.getCurrency());
    }

    private static void checkActive(Account account, String message) {
        if (account.getKeyStatus() != KeyStatus.Active) {
            throw badRequest(message);
        }
    }

    private static void checkCurrency(String currency, Account sender, Account receiver) {
        if (!currency.equals(sender.getCurrency()) || !currency.equals(receiver.getCurrency())) {
            throw badRequest("Transfer currency must match the currency of both accounts.");
        }
    }

    private static void checkTitle(String title) {
        if (title != null && title.length() > MAX_TITLE_LENGTH) {
            throw badRequest("Title is too long.");
        }
    }

    private static TransferException badRequest(String message) {
        return new TransferException(message, HttpStatus.BAD_REQUEST);
    }

    private TransferDtoResponse mapToDto(Transfer transfer) {
        return TransferDtoResponse.builder()
                .id(transfer.getId())
                .title(transfer.getTitle())
                .amount(Money.toMajor(transfer.getAmount(), transfer.getCurrency()))
                .currency(transfer.getCurrency())
                .fromAccountId(transfer.getFromAccount().getId())
                .toAccountId(transfer.getToAccount().getId())
                .fromAccount(AccountSummary.of(transfer.getFromAccount()))
                .toAccount(AccountSummary.of(transfer.getToAccount()))
                .createdAt(createdAt(transfer))
                .localDate(transfer.getLocalDate())
                .localTime(transfer.getLocalTime())
                .build();
    }

    /** Date and time are stored without a zone, as the server clock showed them, and with whole seconds. */
    private static Instant createdAt(Transfer transfer) {
        if (transfer.getLocalDate() == null || transfer.getLocalTime() == null) {
            return null;
        }
        return transfer.getLocalDate().atTime(transfer.getLocalTime()).truncatedTo(ChronoUnit.SECONDS)
                .atZone(ZoneId.systemDefault()).toInstant();
    }
}
