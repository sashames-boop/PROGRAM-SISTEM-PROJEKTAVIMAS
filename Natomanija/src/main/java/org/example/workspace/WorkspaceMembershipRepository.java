package org.example.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WorkspaceMembershipRepository extends JpaRepository<WorkspaceMembership, Long> {

    List<WorkspaceMembership> findAllByUser_Id(Long userId);

    Optional<WorkspaceMembership> findByWorkspace_IdAndUser_Id(Long workspaceId, Long userId);

    Optional<WorkspaceMembership> findByUser_IdAndRole(Long userId, WorkspaceRole role);

    List<WorkspaceMembership> findAllByWorkspace_IdOrderById(Long workspaceId);

    Optional<WorkspaceMembership> findByIdAndWorkspace_Id(Long id, Long workspaceId);
}
