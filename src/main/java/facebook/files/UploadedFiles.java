package facebook.files;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

/** Checks uploads by their content. The name and type declared by the client are not trusted. */
public final class UploadedFiles {

    public static final long MAX_SIZE = 5L * 1024 * 1024;
    private static final long MAX_PIXELS = 40_000_000;
    private static final int MAX_XML_DEPTH = 100;
    private static final int MAX_NAME_LENGTH = 100;

    private UploadedFiles() {
    }

    public static byte[] readImage(MultipartFile file) throws IOException {
        byte[] content = read(file);
        ImageType type = ImageType.detect(content);
        if (type == null) {
            throw unsupported("Only JPEG, PNG and GIF images are accepted.");
        }
        checkImageDecodes(content, type);
        return content;
    }

    public static byte[] readXml(MultipartFile file) throws IOException {
        byte[] content = read(file);
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        try {
            XMLStreamReader reader = factory.createXMLStreamReader(new ByteArrayInputStream(content));
            int depth = 0;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.DTD) {
                    throw unsupported("XML with DOCTYPE is not accepted.");
                }
                if (event == XMLStreamConstants.START_ELEMENT && ++depth > MAX_XML_DEPTH) {
                    throw unsupported("XML is nested too deeply.");
                }
                if (event == XMLStreamConstants.END_ELEMENT) {
                    depth--;
                }
            }
        } catch (XMLStreamException e) {
            throw unsupported("The file is not a well-formed XML document.");
        }
        return content;
    }

    /** Original name for display only. It is never used as a path. */
    public static String displayName(MultipartFile file) {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)
                .replaceAll("[\\p{Cntrl}<>:\"|?*]", "").trim();
        if (name.length() > MAX_NAME_LENGTH) {
            name = name.substring(name.length() - MAX_NAME_LENGTH);
        }
        return name.replace(".", "").isEmpty() ? "file" : name;
    }

    private static byte[] read(MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new InvalidFileException(HttpStatus.BAD_REQUEST, "The file is empty.");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new InvalidFileException(HttpStatus.PAYLOAD_TOO_LARGE, "The file cannot exceed 5 MB.");
        }
        return file.getBytes();
    }

    /** Reads the dimensions first, so a small file cannot make the server decode a gigantic picture. */
    private static void checkImageDecodes(byte[] content, ImageType type) {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(type.name().toLowerCase(Locale.ROOT));
        ImageReader reader = readers.next();
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            reader.setInput(input);
            if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                throw unsupported("The image dimensions are too large.");
            }
            reader.read(0);
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            throw unsupported("The image is damaged or not supported.");
        } finally {
            reader.dispose();
        }
    }

    private static InvalidFileException unsupported(String message) {
        return new InvalidFileException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, message);
    }
}
