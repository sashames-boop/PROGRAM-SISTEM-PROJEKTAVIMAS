package org.example.library;

import org.example.controller.LibraryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class LocalScoreStorageTest {
    @TempDir Path directory;

    @Test
    void generatedKeysAreUniqueAndDeletingIsIdempotent() throws Exception {
        LocalScoreStorage storage = new LocalScoreStorage(directory.resolve("scores").toString());
        byte[] contents = "test bytes".getBytes();
        String first = storage.put(contents);
        String second = storage.put(contents);
        assertNotEquals(first, second);
        assertTrue(first.matches("[a-f0-9-]{36}\\.pdf"));
        assertArrayEquals(contents, storage.read(first));
        storage.delete(first); storage.delete(first);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(LibraryException.class, () -> storage.read(first)).getStatus());
        assertArrayEquals(contents, storage.read(second));
    }

    @Test
    void arbitraryPathsCannotBeReadOrDeleted() throws Exception {
        Path outside = directory.resolve("private.pdf");
        Files.writeString(outside, "private");
        LocalScoreStorage storage = new LocalScoreStorage(directory.resolve("scores").toString());
        for (String key : List.of("../private.pdf", "..\\private.pdf", outside.toString(), "abc.pdf", "")) {
            assertThrows(LibraryException.class, () -> storage.read(key));
            assertThrows(LibraryException.class, () -> storage.delete(key));
        }
        assertEquals("private", Files.readString(outside));
    }

    @Test
    void unavailableDirectoryReturnsSafeStorageError() throws Exception {
        Path blocked = directory.resolve("file"); Files.writeString(blocked, "not a directory");
        LocalScoreStorage storage = new LocalScoreStorage(blocked.toString());
        LibraryException error = assertThrows(LibraryException.class, () -> storage.put(new byte[]{1}));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
        assertEquals("SCORE_STORAGE_UNAVAILABLE", error.getCode());
    }
}
