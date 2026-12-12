package facebook.transfer;

import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** Transfers are permanent: there is intentionally no DELETE, so it answers 405 for everyone. */
@RestController
@RequiredArgsConstructor
// The address without /api is kept only for older clients.
@RequestMapping({"/api/transfers", "/transfers"})
@Tag(name = "Transfers")
public class TransferController {

    private final TransferService transferService;

    @GetMapping
    @Operation(summary = "List transfers", description = "A USER gets transfers sent and received, an ADMIN all of them.")
    public List<TransferDtoResponse> findTransfersByCurrency(@RequestParam(name = "currencyName", required = false) String currencyName) {
        return transferService.findAllTransfers(currencyName);
    }

    @GetMapping("/{transferId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isTransferParty(#transferId)")
    @Operation(summary = "Get a transfer")
    @ErrorResponse(code = 404, message = "Transfer was not found.")
    public TransferDtoResponse findTransferById(@PathVariable(name = "transferId") Long transferId) {
        return transferService.findTransferById(transferId);
    }

    /**
     * Not even an administrator may send money from someone else's account. Repeating a request with
     * the same Idempotency-Key returns the first transfer and does not move money again.
     */
    @PostMapping("/{senderId}")
    @PreAuthorize("@access.isOwnAccount(#senderId)")
    @Operation(summary = "Send money", description = "Both accounts must be active and have the currency of the transfer. "
            + "Repeating the request with the same Idempotency-Key returns the first transfer and does not move money again. Transfers cannot be deleted.",
            responses = @ApiResponse(responseCode = "201", description = "Created", headers = @Header(name = "Idempotent-Replayed",
                    description = "true when the transfer was already made with this key", schema = @Schema(type = "boolean"))))
    @ErrorResponse(code = 400, message = "Amount must be positive.")
    @ErrorResponse(code = 400, message = "Receiver is inactive.")
    @ErrorResponse(code = 400, message = "Transfer currency must match the currency of both accounts.")
    @ErrorResponse(code = 404, message = "Account was not found.")
    @ErrorResponse(code = 409, message = "Insufficient balance.")
    @ErrorResponse(code = 409, message = "This Idempotency-Key was already used for a different transfer.")
    public ResponseEntity<TransferDtoResponse> createTransfer(@PathVariable Long senderId,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody TransferDtoRequest transferDtoRequest) {
        TransferResult result = transferService.createTransfer(senderId, idempotencyKey, transferDtoRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Idempotent-Replayed", String.valueOf(result.isReplayed()))
                .body(result.getTransfer());
    }

    @PutMapping("/{transferId}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("@access.isTransferSender(#transferId)")
    @Operation(summary = "Change the title of a transfer")
    @ErrorResponse(code = 400, message = "Title is required.")
    @ErrorResponse(code = 409, message = "Only the title of a transfer can be changed.")
    public TransferDtoResponse updateTransfer(@PathVariable(name = "transferId") Long transferId, @RequestBody TransferTitleRequest request) {
        return transferService.updateTitle(transferId, request);
    }

    @GetMapping("/statistics")
    @Operation(summary = "Sum of transfers in all currencies", description = "Adds up different currencies, so it makes sense only when one is used. Prefer /summary.")
    public BigDecimal sumTransfers() {
        return transferService.sumTransfers();
    }

    @GetMapping("/statistics/{currencyName}")
    @Operation(summary = "Sum of transfers in one currency", description = "Zero when there are none.")
    public BigDecimal sumTransfersByCurrency(@PathVariable(name = "currencyName") String currencyName) {
        return transferService.sumTransfersByCurrency(currencyName);
    }

    @GetMapping("/summary")
    @Operation(summary = "Totals per currency", description = "Sum and number of transfers, separately for every currency. A USER gets sent and received ones together.")
    public List<CurrencySummary> summary() {
        return transferService.summary();
    }

    @GetMapping("/currency")
    @Operation(summary = "Currencies used in transfers")
    public Set<String> typeOfCurrency() {
        return transferService.typeOfCurrency();
    }
}
