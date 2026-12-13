package org.example.library;

import org.example.controller.LibraryException;
import org.example.library.*;
import org.example.transposition.Transposition;
import org.example.workspace.Workspace;
import org.example.workspace.WorkspaceAccess;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class LibraryService {
    private final SongRepository songs;
    private final WorkspaceAccess access;
    private final ScoreService scores;
    private final LearningProgressRepository progress;
    private final Transposition transposition = new Transposition();

    public LibraryService(SongRepository songs, WorkspaceAccess access, ScoreService scores, LearningProgressRepository progress) {
        this.songs = songs;
        this.access = access;
        this.scores = scores;
        this.progress = progress;
    }

    public List<SongResponse> getSongs(Long workspaceId, Long userId, String query) {
        access.requireMember(workspaceId, userId);
        String search = query == null ? "" : query.trim();
        if (search.length() > 255) throw new IllegalArgumentException("Paieška negali viršyti 255 simbolių.");
        var bySong = progress.findAllByUser_IdAndSong_Workspace_Id(userId, workspaceId).stream()
                .collect(Collectors.toMap(item -> item.getSong().getId(), item -> item));
        return songs.search(workspaceId, search).stream().map(song -> SongResponse.from(song, bySong.get(song.getId()))).toList();
    }

    public SongResponse getSong(Long workspaceId, Long userId, Long songId) {
        access.requireMember(workspaceId, userId);
        return responseForUser(findSong(workspaceId, songId), userId);
    }

    @Transactional
    public SongResponse addSong(Long workspaceId, Long userId, SongRequest request) {
        Workspace workspace = access.requireOwner(workspaceId, userId).getWorkspace();
        Song song = new Song(workspace, null, null, null, null, null);
        applyMetadata(song, request);
        return SongResponse.from(songs.save(song));
    }

    @Transactional
    public SongResponse updateSong(Long workspaceId, Long userId, Long songId, SongRequest request) {
        access.requireOwner(workspaceId, userId);
        Song song = findSongForUpdate(workspaceId, songId);
        applyMetadata(song, request);
        return responseForUser(song, userId);
    }

    @Transactional
    public SongResponse updateProgress(Long workspaceId, Long userId, Long songId, LearningStatus status) {
        var membership = access.requireMember(workspaceId, userId);
        Song song = findSongForUpdate(workspaceId, songId);
        if (status == null) throw new IllegalArgumentException("Pasirinkite mokymosi būseną.");
        LearningProgress state = progress.findByUser_IdAndSong_Id(userId, songId).orElseGet(() ->
                new LearningProgress(membership.getUser(), song));
        state.updateStatus(status);
        return SongResponse.from(song, progress.save(state));
    }

    @Transactional
    public void clearProgress(Long workspaceId, Long userId, Long songId) {
        access.requireMember(workspaceId, userId);
        findSongForUpdate(workspaceId, songId);
        progress.findByUser_IdAndSong_Id(userId, songId).ifPresent(progress::delete);
    }

    private SongResponse responseForUser(Song song, Long userId) {
        return SongResponse.from(song, progress.findByUser_IdAndSong_Id(userId, song.getId()).orElse(null));
    }

    @Transactional
    public void deleteSong(Long workspaceId, Long userId, Long songId) {
        access.requireOwner(workspaceId, userId);
        Song song = findSongForUpdate(workspaceId, songId);
        scores.removeStoredScore(song);
        songs.delete(song);
    }

    private Song findSongForUpdate(Long workspaceId, Long songId) {
        return songs.findForUpdate(songId, workspaceId).orElseThrow(() ->
                new LibraryException(HttpStatus.NOT_FOUND, "SONG_NOT_FOUND", "Kūrinys nerastas arba neprieinamas."));
    }

    private Song findSong(Long workspaceId, Long songId) {
        return songs.findByIdAndWorkspace_Id(songId, workspaceId).orElseThrow(() ->
                new LibraryException(HttpStatus.NOT_FOUND, "SONG_NOT_FOUND", "Kūrinys nerastas arba neprieinamas."));
    }

    private void applyMetadata(Song song, SongRequest request) {
        if (request == null) throw new IllegalArgumentException("Pateikite kūrinio duomenis.");

        String title = optionalText(request.title(), 255, "Pavadinimas");
        if (title == null) throw new IllegalArgumentException("Kūrinio pavadinimas turi būti pateiktas.");

        String artist = optionalText(request.artist(), 255, "Autorius");

        String key = optionalText(request.originalKey(), 3, "Tonacija");
        if (key != null) key = transposition.transposeByStep(key, 0);

        String progression = optionalText(request.progression(), 1000, "Akordų seka");
        if (progression != null) {
            progression = transposition.transposeByStep(progression, 0);
            if (progression.length() > 1000) throw new IllegalArgumentException("Akordų seka negali viršyti 1000 simbolių.");
        }

        if (request.bpm() != null && request.bpm() <= 0) throw new IllegalArgumentException("BPM turi būti teigiamas sveikasis skaičius.");
        song.setTitle(title);
        song.setArtist(artist);
        song.setOriginalKey(key);
        song.setProgression(progression);
        song.setBpm(request.bpm());
    }

    private String optionalText(String text, int limit, String field) {
        if (text == null || text.isBlank()) return null;
        String trimmed = text.trim();
        if (trimmed.length() > limit) throw new IllegalArgumentException(field + ": leidžiama iki " + limit + " simbolių.");
        return trimmed;
    }
}
