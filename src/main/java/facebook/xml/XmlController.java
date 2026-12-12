package facebook.xml;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/** XML files have no owner, so nobody but an administrator can be given access. */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/xml")
@PreAuthorize("hasRole('ADMIN')")
public class XmlController {

    private final XmlService xmlService;

    @GetMapping
    public List<XmlDtoResponse> getAllXml() {
        return xmlService.findAll();
    }

    @PostMapping("/upload")
    public XmlDtoResponse uploadXml(@RequestParam("xml") MultipartFile xml) throws IOException {
        log.info("XML upload started.");
        return xmlService.uploadXml(xml);
    }

    @GetMapping("/download/{xmlId}")
    public ResponseEntity<byte[]> downloadXml(@PathVariable Long xmlId) {
        log.info("XML download started.");
        return xmlService.downloadXml(xmlId).asDownload();
    }

    @GetMapping("/json/{xmlId}")
    public String mapToJson(@PathVariable Long xmlId) throws IOException {
        log.info("XML mapping to Json started.");
        return xmlService.mapToJson(xmlId);
    }

    @DeleteMapping("/{xmlId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteXml(@PathVariable Long xmlId) {
        xmlService.deleteXml(xmlId);
    }
}
