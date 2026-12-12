package facebook.files;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.apache.poi.xwpf.usermodel.Document;
import org.springframework.http.MediaType;

/** Recognised by the first bytes of the file. */
@Getter
@RequiredArgsConstructor
public enum ImageType {

    JPEG(MediaType.IMAGE_JPEG, Document.PICTURE_TYPE_JPEG, new int[]{0xFF, 0xD8, 0xFF}),
    PNG(MediaType.IMAGE_PNG, Document.PICTURE_TYPE_PNG, new int[]{0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}),
    GIF(MediaType.IMAGE_GIF, Document.PICTURE_TYPE_GIF, new int[]{'G', 'I', 'F', '8'});

    private final MediaType mediaType;
    private final int wordPictureType;
    private final int[] signature;

    /** Returns null for anything else. */
    public static ImageType detect(byte[] content) {
        for (ImageType type : values()) {
            if (type.matches(content)) {
                return type;
            }
        }
        return null;
    }

    private boolean matches(byte[] content) {
        if (content == null || content.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((content[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
