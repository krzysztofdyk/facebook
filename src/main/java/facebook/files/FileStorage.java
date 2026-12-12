package facebook.files;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * The only place that writes files to disk. The name never contains anything from the user and an
 * existing file is never overwritten.
 */
@Component
public class FileStorage {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private final Path directory;

    public FileStorage(@Value("${files.dir}") String directory) {
        this.directory = Paths.get(directory).toAbsolutePath().normalize();
    }

    public GeneratedFile save(FileKind kind, byte[] content) {
        String name = kind.getPrefix() + "_" + LocalDateTime.now().format(TIMESTAMP) + "_" + UUID.randomUUID()
                + "." + kind.getExtension();
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(name), content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write a generated file.", e);
        }
        return new GeneratedFile(name, kind, content);
    }
}
