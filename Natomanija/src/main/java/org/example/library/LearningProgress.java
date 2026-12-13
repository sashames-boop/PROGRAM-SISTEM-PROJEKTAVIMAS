package org.example.library;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "learning_progress", uniqueConstraints = @UniqueConstraint(
        name = "uk_learning_progress_user_song", columnNames = {"user_id", "song_id"}),
        indexes = @Index(name = "idx_learning_progress_song", columnList = "song_id"))
public class LearningProgress {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "song_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Song song;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LearningStatus status;
    @Column(nullable = false)
    private Instant updatedAt;

    protected LearningProgress() { }

    public LearningProgress(User user, Song song) { this.user = user; this.song = song; }
    public Long getId() { return id; }
    public Song getSong() { return song; }
    public LearningStatus getStatus() { return status; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void updateStatus(LearningStatus status) {
        this.status = status;
        updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
