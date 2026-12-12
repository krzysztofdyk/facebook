package facebook.excel;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/accounts")
@Tag(name = "Reports")
public class ExcelController {

    private final ExcelService excelService;

    @GetMapping("/xlsx")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Excel: list of accounts", description = "The header Content-Disposition has the file name.",
            responses = @ApiResponse(responseCode = "200", description = "OK", content =
                    @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            schema = @Schema(type = "string", format = "binary"))))
    public ResponseEntity<byte[]> downloadAccountsExcel() {
        return excelService.downloadAccountsExcel().asDownload();
    }
}
