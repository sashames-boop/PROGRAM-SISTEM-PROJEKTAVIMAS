package org.example.library;

public record SongResponse(Long id, Long workspaceId, String title, String artist, String originalKey,
                           String progression, Integer bpm, boolean hasScore, String scoreOriginalName) {
    public static SongResponse from(Song song) {
        return new SongResponse(song.getId(), song.getWorkspace().getId(), song.getTitle(), song.getArtist(),
                song.getOriginalKey(), song.getProgression(), song.getBpm(),
                song.getScoreStorageKey() != null, song.getScoreOriginalName());
    }
}
