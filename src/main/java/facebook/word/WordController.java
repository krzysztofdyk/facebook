package facebook.word;

import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Reports")
public class WordController {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final WordService wordService;

    @GetMapping("/transfers-history/{transferId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isTransferParty(#transferId)")
    @Operation(summary = "Word: confirmation of a transfer", description = "The header Content-Disposition has the file name.",
            responses = @ApiResponse(responseCode = "200", description = "OK", content = @Content(mediaType = DOCX,
                    schema = @Schema(type = "string", format = "binary"))))
    @ErrorResponse(code = 404, message = "Transfer was not found.")
    public ResponseEntity<byte[]> downloadTransferConfirmationByTransferId(@PathVariable(name = "transferId") Long transferId) {
        return wordService.createTransferConfirmationReport(transferId).asDownload();
    }

    @GetMapping("/accounts-history/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @Operation(summary = "Word: transfers sent from an account", description = "The header Content-Disposition has the file name.",
            responses = @ApiResponse(responseCode = "200", description = "OK", content = @Content(mediaType = DOCX,
                    schema = @Schema(type = "string", format = "binary"))))
    @ErrorResponse(code = 404, message = "Account was not found.")
    public ResponseEntity<byte[]> downloadTransfersByAccountId(@PathVariable(name = "accountId") Long accountId) {
        return wordService.createAllTransfersReport(accountId).asDownload();
    }

    @GetMapping("/profile/{accountId}")
    @PreAuthorize("hasRole('ADMIN') or @access.isOwnAccount(#accountId)")
    @Operation(summary = "Word: profile with the photo", description = "The header Content-Disposition has the file name.",
            responses = @ApiResponse(responseCode = "200", description = "OK", content = @Content(mediaType = DOCX,
                    schema = @Schema(type = "string", format = "binary"))))
    @ErrorResponse(code = 404, message = "Account was not found.")
    public ResponseEntity<byte[]> downloadProfileByAccountId(@PathVariable(name = "accountId") Long accountId) {
        return wordService.createProfileByAccountId(accountId).asDownload();
    }
}
