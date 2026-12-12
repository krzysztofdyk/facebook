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
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class XmlService {

    private final XmlRepository xmlRepository;
    private final FileStorage fileStorage;

    public void uploadXml(MultipartFile xmlFile) throws IOException {
        xmlRepository.save(Xml.builder()
                .xmlByte(UploadedFiles.readXml(xmlFile))
                .xmlName(UploadedFiles.displayName(xmlFile))
                .build());
        log.info("XML upload finished.");
    }

    public GeneratedFile downloadXml(Long xmlId) {
        GeneratedFile file = fileStorage.save(FileKind.XML, getXml(xmlId).getXmlByte());
        log.info("XML download finished.");
        return file;
    }

    /** XmlMapper ignores DTDs and external entities by default, which also covers files stored earlier. */
    public String mapToJson(Long xmlId) throws IOException {
        JsonNode node = new XmlMapper().readTree(getXml(xmlId).getXmlByte());
        return new ObjectMapper().writeValueAsString(node);
    }

    @Transactional(readOnly = true)
    public List<XmlDtoResponse> findAll() {
        return xmlRepository.findAll().stream()
                .map(xml -> XmlDtoResponse.builder().id(xml.getId()).name(xml.getXmlName()).build())
                .collect(Collectors.toList());
    }

    private Xml getXml(Long xmlId) {
        return xmlRepository.findById(xmlId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "XML file was not found."));
    }
}
