package facebook.files;

import lombok.Getter;
import org.springframework.http.MediaType;

/** Files the application may write. Names are built from these constants only. */
@Getter
public enum FileKind {

    TRANSFER_CONFIRMATION("transfer-confirmation", "docx", Constants.DOCX),
    TRANSFER_HISTORY("transfer-history", "docx", Constants.DOCX),
    PROFILE("profile", "docx", Constants.DOCX),
    ACCOUNTS("accounts", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    XML("xml", "xml", "application/xml");

    private final String prefix;
    private final String extension;
    private final MediaType mediaType;

    FileKind(String prefix, String extension, String mediaType) {
        this.prefix = prefix;
        this.extension = extension;
        this.mediaType = MediaType.parseMediaType(mediaType);
    }

    private static class Constants {
        private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    }
}
