package facebook.transfer;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** Transfers are permanent: there is intentionally no DELETE, so it answers 405 for everyone. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService transferService;

    @GetMapping
    public List<TransferDtoResponse> findTransfersByCurrency(@RequestParam(name = "currencyName", required = false) String currencyName) {
        return transferService.findAllTransfers(currencyName);
    }

    @GetMapping("/{transferId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isTransferParty(#transferId)")
    public TransferDtoResponse findTransferById(@PathVariable(name = "transferId") Long transferId) {
        return transferService.findTransferById(transferId);
    }

    /** Not even an administrator may send money from someone else's account. */
    @PostMapping("/{senderId}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@access.isOwnAccount(#senderId)")
    public HttpStatus createTransfer(@PathVariable Long senderId, @RequestBody TransferDtoRequest transferDtoRequest) {
        transferService.createTransfer(senderId, transferDtoRequest);
        return HttpStatus.CREATED;
    }

    @PutMapping("/{transferId}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("@access.isTransferSender(#transferId)")
    public TransferDtoResponse updateTransfer(@PathVariable(name = "transferId") Long transferId, @RequestBody TransferTitleRequest request) {
        return transferService.updateTitle(transferId, request);
    }

    @GetMapping("/statistics")
    public BigDecimal sumTransfers() {
        return transferService.sumTransfers();
    }

    @GetMapping("/statistics/{currencyName}")
    public BigDecimal sumTransfersByCurrency(@PathVariable(name = "currencyName") String currencyName) {
        return transferService.sumTransfersByCurrency(currencyName);
    }

    @GetMapping("/currency")
    public Set<String> typeOfCurrency() {
        return transferService.typeOfCurrency();
    }
}
