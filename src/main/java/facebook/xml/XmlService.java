package facebook.xml;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import facebook.files.FileKind;
import facebook.files.FileStorage;
import facebook.files.GeneratedFile;
import facebook.files.UploadedFiles;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class XmlService {

    private final XmlRepository xmlRepository;
    private final FileStorage fileStorage;

    public XmlDtoResponse uploadXml(MultipartFile xmlFile) throws IOException {
        Xml saved = xmlRepository.save(Xml.builder()
                .xmlByte(UploadedFiles.readXml(xmlFile))
                .xmlName(UploadedFiles.displayName(xmlFile))
                .build());
        log.info("XML upload finished.");
        return new XmlDtoResponse(saved.getId(), saved.getXmlName());
    }

    public GeneratedFile downloadXml(Long xmlId) {
        GeneratedFile file = fileStorage.save(FileKind.XML, getContent(xmlId));
        log.info("XML download finished.");
        return file;
    }

    public void deleteXml(Long xmlId) {
        if (xmlRepository.deleteXml(xmlId) == 0) {
            throw notFound();
        }
        log.info("XML file {} was deleted.", xmlId);
    }

    /** XmlMapper ignores DTDs and external entities by default, which also covers files stored earlier. */
    public String mapToJson(Long xmlId) throws IOException {
        JsonNode node = new XmlMapper().readTree(getContent(xmlId));
        return new ObjectMapper().writeValueAsString(node);
    }

    @Transactional(readOnly = true)
    public List<XmlDtoResponse> findAll() {
        return xmlRepository.findAllWithoutContent();
    }

    private byte[] getContent(Long xmlId) {
        byte[] content = xmlRepository.findById(xmlId).orElseThrow(XmlService::notFound).getXmlByte();
        if (content == null) {
            log.warn("XML file {} has no content. Was db/manual/05_migrate_files.sql run?", xmlId);
            throw notFound();
        }
        return content;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "XML file was not found.");
    }
}
