package org.example.workspace;

import org.example.auth.CurrentUserService;
import org.example.controller.LibraryException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class WorkspaceAccess {
    private final WorkspaceMembershipRepository memberships;
    private final CurrentUserService currentUser;

    public WorkspaceAccess(WorkspaceMembershipRepository memberships, CurrentUserService currentUser) {
        this.memberships = memberships;
        this.currentUser = currentUser;
    }

    public WorkspaceMembership requireMember(Long workspaceId, Long userId) {
        currentUser.getCurrentUser(userId);
        return memberships.findByWorkspace_IdAndUser_Id(workspaceId, userId).orElseThrow(() ->
                new LibraryException(HttpStatus.NOT_FOUND, "WORKSPACE_NOT_FOUND", "Erdvė nerasta arba neprieinama."));
    }

    public WorkspaceMembership requireOwner(Long workspaceId, Long userId) {
        WorkspaceMembership membership = requireMember(workspaceId, userId);
        if (membership.getRole() != WorkspaceRole.OWNER) {
            throw new LibraryException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Šį veiksmą gali atlikti tik erdvės savininkas.");
        }
        return membership;
    }
}
