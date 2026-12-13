package org.example.library;

import java.time.Instant;

public record SongResponse(Long id, Long workspaceId, String title, String artist, String originalKey,
                           String progression, Integer bpm, boolean hasScore, String scoreOriginalName,
                           LearningStatus learningStatus, Instant progressUpdatedAt) {
    public static SongResponse from(Song song) {
        return from(song, null);
    }

    public static SongResponse from(Song song, LearningProgress progress) {
        return new SongResponse(song.getId(), song.getWorkspace().getId(), song.getTitle(), song.getArtist(),
                song.getOriginalKey(), song.getProgression(), song.getBpm(),
                song.getScoreStorageKey() != null, song.getScoreOriginalName(),
                progress == null ? null : progress.getStatus(), progress == null ? null : progress.getUpdatedAt());
    }
}
