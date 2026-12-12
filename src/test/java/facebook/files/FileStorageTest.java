package facebook.files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileStorageTest {

    @TempDir
    Path directory;

    @Test
    void everyFileGetsItsOwnGeneratedName() throws Exception {
        FileStorage storage = new FileStorage(directory.resolve("new-folder").toString());

        GeneratedFile first = storage.save(FileKind.XML, new byte[]{1});
        GeneratedFile second = storage.save(FileKind.XML, new byte[]{2});

        assertNotEquals(first.getName(), second.getName());
        assertTrue(first.getName().matches("xml_[0-9_-]+_[0-9a-f-]{36}\\.xml"), first.getName());
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(directory.resolve("new-folder").resolve(first.getName())));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(directory.resolve("new-folder").resolve(second.getName())));
        assertEquals(FileKind.XML, first.getKind());
    }
}
