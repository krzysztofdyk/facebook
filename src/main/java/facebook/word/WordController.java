package facebook.word;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/accounts")
public class WordController {

    private final WordService wordService;

    @GetMapping("/transfers-history/{transferId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isTransferParty(#transferId)")
    public ResponseEntity<byte[]> downloadTransferConfirmationByTransferId(@PathVariable(name = "transferId") Long transferId) {
        return wordService.createTransferConfirmationReport(transferId).asDownload();
    }

    @GetMapping("/accounts-history/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public ResponseEntity<byte[]> downloadTransfersByAccountId(@PathVariable(name = "accountId") Long accountId) {
        return wordService.createAllTransfersReport(accountId).asDownload();
    }

    @GetMapping("/profile/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    public ResponseEntity<byte[]> downloadProfileByAccountId(@PathVariable(name = "accountId") Long accountId) {
        return wordService.createProfileByAccountId(accountId).asDownload();
    }
}
