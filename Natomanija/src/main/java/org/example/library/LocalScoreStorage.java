package org.example.library;

import org.example.controller.LibraryException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "natomanija.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalScoreStorage implements ScoreStorage {
    private final Path root;

    public LocalScoreStorage(@Value("${natomanija.storage.path:./data/scores}") String directory) {
        root = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public String put(byte[] contents) {
        String key = UUID.randomUUID() + ".pdf";
        Path file = resolve(key);
        try {
            Files.createDirectories(root);
            Files.write(file, contents, StandardOpenOption.CREATE_NEW);
            return key;
        } catch (IOException error) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException cleanupError) {
                error.addSuppressed(cleanupError);
            }
            throw unavailable();
        }
    }

    @Override
    public byte[] read(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (NoSuchFileException error) {
            throw new LibraryException(HttpStatus.NOT_FOUND, "SCORE_NOT_FOUND", "PDF failas nerastas.");
        } catch (IOException error) {
            throw unavailable();
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException error) {
            throw unavailable();
        }
    }

    private Path resolve(String key) {
        if (key == null || !key.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}\\.pdf")) {
            throw new LibraryException(HttpStatus.NOT_FOUND, "SCORE_NOT_FOUND", "PDF failas nerastas.");
        }
        return root.resolve(key);
    }

    private LibraryException unavailable() {
        return new LibraryException(HttpStatus.SERVICE_UNAVAILABLE, "SCORE_STORAGE_UNAVAILABLE", "PDF saugykla šiuo metu nepasiekiama. Bandykite dar kartą.");
    }
}
