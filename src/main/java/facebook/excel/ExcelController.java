package facebook.excel;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/accounts")
public class ExcelController {

    private final ExcelService excelService;

    @GetMapping("/xlsx")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> downloadAccountsExcel() {
        return excelService.downloadAccountsExcel().asDownload();
    }
}
