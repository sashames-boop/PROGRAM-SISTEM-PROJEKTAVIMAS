package org.example.library;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface SongRepository extends JpaRepository<Song, Long> {
    Optional<Song> findByIdAndWorkspace_Id(Long id, Long workspaceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Song s where s.id = :id and s.workspace.id = :workspaceId")
    Optional<Song> findForUpdate(@Param("id") Long id, @Param("workspaceId") Long workspaceId);

    @Query("select s from Song s where s.workspace.id = :workspaceId and " +
            "(:query = '' or locate(lower(:query), lower(s.title)) > 0 or " +
            "locate(lower(:query), lower(coalesce(s.artist, ''))) > 0) order by s.id")
    List<Song> search(@Param("workspaceId") Long workspaceId, @Param("query") String query);
}
