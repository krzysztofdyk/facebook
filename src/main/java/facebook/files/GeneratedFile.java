package facebook.files;

import lombok.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

@Value
public class GeneratedFile {

    String name;
    FileKind kind;
    byte[] content;

    public ResponseEntity<byte[]> asDownload() {
        return ResponseEntity.ok()
                .contentType(kind.getMediaType())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .body(content);
    }
}
