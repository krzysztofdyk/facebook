package facebook.xml;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/xml")
@PreAuthorize("hasRole('ADMIN')") // XML files have no owner, so nobody else can be given access
@Data
public class XmlController {

    private final XmlRepository xmlRepository;
    private final XmlService xmlService;

    @GetMapping
    public List<XmlDtoResponse> getAllXml() {
        List<Xml> xmlList = xmlRepository.findAll();
        return xmlService.mapToDtoList(xmlList);
    }

    @PostMapping("/upload")
    public void uploadXml(@RequestBody MultipartFile xml) throws IOException {
        log.info("XML upload started.");
        xmlService.uploadXml(xml);
    }

    @GetMapping("/download/{xmlId}")
    public void downloadXml(@PathVariable Long xmlId) {
        log.info("XML download started.");
        xmlService.downloadXml(xmlId);
    }

    @GetMapping("/json/{xmlId}")
    public String mapToJson(@PathVariable Long xmlId) throws IOException {
        log.info("XML mapping to Json started.");
        return xmlService.mapToJson(xmlId);
    }
}
