package org.example.library;

import org.example.controller.LibraryException;
import org.example.workspace.WorkspaceAccess;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Service
@Transactional(readOnly = true)
public class ScoreService {
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(ScoreService.class);
    private final SongRepository songs;
    private final WorkspaceAccess access;
    private final ScoreStorage storage;
    private final LearningProgressRepository progress;

    public ScoreService(SongRepository songs, WorkspaceAccess access, ScoreStorage storage, LearningProgressRepository progress) {
        this.songs = songs;
        this.access = access;
        this.storage = storage;
        this.progress = progress;
    }

    @Transactional
    public SongResponse replace(Long workspaceId, Long userId, Long songId, MultipartFile file) {
        access.requireOwner(workspaceId, userId);
        Song song = lockedSong(workspaceId, songId);
        byte[] contents = validatedPdf(file);
        String newKey = storage.put(contents);
        cleanupAfterCompletion(newKey, false);
        cleanupAfterCompletion(song.getScoreStorageKey(), true);
        song.setScoreStorageKey(newKey);
        song.setScoreOriginalName(displayName(file.getOriginalFilename()));
        return SongResponse.from(song, progress.findByUser_IdAndSong_Id(userId, songId).orElse(null));
    }

    public ScoreFile read(Long workspaceId, Long userId, Long songId) {
        access.requireMember(workspaceId, userId);
        Song song = songs.findByIdAndWorkspace_Id(songId, workspaceId).orElseThrow(this::songNotFound);
        if (song.getScoreStorageKey() == null) {
            throw new LibraryException(HttpStatus.NOT_FOUND, "SCORE_NOT_FOUND", "Kūriniui PDF dar nepridėtas.");
        }
        return new ScoreFile(song.getScoreOriginalName(), storage.read(song.getScoreStorageKey()));
    }

    @Transactional
    public void remove(Long workspaceId, Long userId, Long songId) {
        access.requireOwner(workspaceId, userId);
        removeStoredScore(lockedSong(workspaceId, songId));
    }


    void removeStoredScore(Song song) {
        cleanupAfterCompletion(song.getScoreStorageKey(), true);
        song.setScoreStorageKey(null);
        song.setScoreOriginalName(null);
    }

    private Song lockedSong(Long workspaceId, Long songId) {
        return songs.findForUpdate(songId, workspaceId).orElseThrow(this::songNotFound);
    }

    private LibraryException songNotFound() {
        return new LibraryException(HttpStatus.NOT_FOUND, "SONG_NOT_FOUND", "Kūrinys nerastas arba neprieinamas.");
    }

    private byte[] validatedPdf(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Pasirinkite PDF failą.");
        if (file.getSize() > MAX_BYTES) throw tooLarge();
        byte[] contents;
        try { contents = file.getBytes(); }
        catch (IOException error) {
            throw new LibraryException(HttpStatus.BAD_REQUEST, "INVALID_PDF", "Nepavyko perskaityti įkeliamo failo.");
        }
        if (contents.length > MAX_BYTES) throw tooLarge();
        String header = new String(contents, 0, Math.min(contents.length, 8), StandardCharsets.US_ASCII);
        String tail = new String(contents, Math.max(0, contents.length - 1024), Math.min(contents.length, 1024), StandardCharsets.US_ASCII);
        if (!header.startsWith("%PDF-") || !tail.contains("%%EOF")) {
            throw new LibraryException(HttpStatus.BAD_REQUEST, "INVALID_PDF", "Failas turi būti PDF formatu.");
        }
        return contents;
    }

    private LibraryException tooLarge() {
        return new LibraryException(HttpStatus.CONTENT_TOO_LARGE, "SCORE_TOO_LARGE", "PDF negali viršyti 10 MiB.");
    }

    private String displayName(String name) {
        if (name == null) return "natos.pdf";
        String normalized = name.replace('\\', '/');
        normalized = normalized.substring(normalized.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").trim();
        if (normalized.isEmpty()) return "natos.pdf";
        return normalized.length() > 255 ? normalized.substring(0, 255) : normalized;
    }

    private void cleanupAfterCompletion(String key, boolean committed) {
        if (key == null) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                int expectedStatus = committed ? STATUS_COMMITTED : STATUS_ROLLED_BACK;
                if (status != expectedStatus) return;
                try { storage.delete(key); }
                catch (RuntimeException error) {
                    log.warn("Nepavyko pašalinti nebenaudojamo PDF {}. Reikalingas saugyklos valymas.", key, error);
                }
            }
        });
    }

    public record ScoreFile(String filename, byte[] contents) { }
}
