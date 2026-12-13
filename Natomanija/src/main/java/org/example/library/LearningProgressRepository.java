package org.example.library;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LearningProgressRepository extends JpaRepository<LearningProgress, Long> {
    Optional<LearningProgress> findByUser_IdAndSong_Id(Long userId, Long songId);
    List<LearningProgress> findAllByUser_IdAndSong_Workspace_Id(Long userId, Long workspaceId);
    long countBySong_Id(Long songId);
}
