package facebook.xml;

import facebook.openapi.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "XML files")
public class XmlController {

    private final XmlService xmlService;

    @GetMapping
    @Operation(summary = "List XML files", description = "Without their content.")
    public List<XmlDtoResponse> getAllXml() {
        return xmlService.findAll();
    }

    @PostMapping("/upload")
    @Operation(summary = "Upload an XML file", description = "Up to 5 MB, well-formed and without DOCTYPE.")
    @ErrorResponse(code = 400, message = "The file has to be sent as multipart/form-data.")
    @ErrorResponse(code = 413, message = "The file is too large.")
    @ErrorResponse(code = 415, message = "The file is not a well-formed XML document.")
    public XmlDtoResponse uploadXml(@RequestParam("xml") MultipartFile xml) throws IOException {
        log.info("XML upload started.");
        return xmlService.uploadXml(xml);
    }

    @GetMapping("/download/{xmlId}")
    @Operation(summary = "Download an XML file", description = "The header Content-Disposition has the file name.",
            responses = @ApiResponse(responseCode = "200", description = "OK", content =
                    @Content(mediaType = "application/xml", schema = @Schema(type = "string", format = "binary"))))
    @ErrorResponse(code = 404, message = "XML file was not found.")
    public ResponseEntity<byte[]> downloadXml(@PathVariable Long xmlId) {
        log.info("XML download started.");
        return xmlService.downloadXml(xmlId).asDownload();
    }

    @GetMapping("/json/{xmlId}")
    @Operation(summary = "Read an XML file as JSON", description = "The fields depend on the file.",
            responses = @ApiResponse(responseCode = "200", description = "OK", content =
                    @Content(mediaType = "application/json", schema = @Schema(type = "object", example = "{\"title\": \"Report\"}"))))
    @ErrorResponse(code = 404, message = "XML file was not found.")
    public String mapToJson(@PathVariable Long xmlId) throws IOException {
        log.info("XML mapping to Json started.");
        return xmlService.mapToJson(xmlId);
    }

    @DeleteMapping("/{xmlId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an XML file")
    @ErrorResponse(code = 404, message = "XML file was not found.")
    public void deleteXml(@PathVariable Long xmlId) {
        xmlService.deleteXml(xmlId);
    }
}
