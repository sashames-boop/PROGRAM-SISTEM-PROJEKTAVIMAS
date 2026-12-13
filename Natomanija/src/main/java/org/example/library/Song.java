package org.example.library;

import jakarta.persistence.*;
import org.example.workspace.Workspace;

@Entity
@Table(name = "song", indexes = @Index(name = "idx_song_workspace", columnList = "workspace_id"))
public class Song {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;
    @Column(nullable = false)
    private String title;
    private String artist;
    private String originalKey;
    @Column(columnDefinition = "text")
    private String progression;
    private Integer bpm;
    private String scoreStorageKey;
    private String scoreOriginalName;

    public Song() { }

    public Song(Workspace workspace, String title, String artist, String originalKey, String progression, Integer bpm) {
        this.workspace = workspace;
        this.title = title;
        this.artist = artist;
        this.originalKey = originalKey;
        this.progression = progression;
        this.bpm = bpm;
    }

    public Long getId() { return id; }
    public Workspace getWorkspace() { return workspace; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getArtist() { return artist; }
    public void setArtist(String artist) { this.artist = artist; }

    public String getOriginalKey() { return originalKey; }
    public void setOriginalKey(String originalKey) { this.originalKey = originalKey; }

    public String getProgression() { return progression; }
    public void setProgression(String progression) { this.progression = progression; }

    public Integer getBpm() { return bpm; }
    public void setBpm(Integer bpm) { this.bpm = bpm; }

    public String getScoreStorageKey() { return scoreStorageKey; }
    public void setScoreStorageKey(String scoreStorageKey) { this.scoreStorageKey = scoreStorageKey; }

    public String getScoreOriginalName() { return scoreOriginalName; }
    public void setScoreOriginalName(String scoreOriginalName) { this.scoreOriginalName = scoreOriginalName; }
}
