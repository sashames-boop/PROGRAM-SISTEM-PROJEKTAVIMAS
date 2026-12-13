package org.example.workspace;

import org.example.auth.CurrentUserService;
import org.example.controller.LibraryException;
import org.example.library.User;
import org.example.library.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class WorkspaceService {
    private final WorkspaceMembershipRepository memberships;
    private final UserRepository users;
    private final WorkspaceAccess access;
    private final CurrentUserService currentUser;

    public WorkspaceService(WorkspaceMembershipRepository memberships, UserRepository users,
                            WorkspaceAccess access, CurrentUserService currentUser) {
        this.memberships = memberships;
        this.users = users;
        this.access = access;
        this.currentUser = currentUser;
    }

    public List<WorkspaceResponse> getWorkspaces(Long userId) {
        currentUser.getCurrentUser(userId);
        return memberships.findAllByUser_Id(userId).stream().map(WorkspaceResponse::from)
                .sorted(Comparator.comparing(WorkspaceResponse::role).thenComparing(WorkspaceResponse::id)).toList();
    }

    public WorkspaceResponse getWorkspace(Long workspaceId, Long userId) {
        return WorkspaceResponse.from(access.requireMember(workspaceId, userId));
    }

    @Transactional
    public WorkspaceResponse renameWorkspace(Long workspaceId, Long userId, String name) {
        return updateSettings(workspaceId, userId, name, null);
    }

    @Transactional
    public WorkspaceResponse changeOutputNotation(Long workspaceId, Long userId, OutputNotation notation) {
        return updateSettings(workspaceId, userId, null, notation);
    }

    @Transactional
    public WorkspaceResponse updateSettings(Long workspaceId, Long userId, String name, OutputNotation notation) {
        WorkspaceMembership membership = access.requireOwner(workspaceId, userId);
        if (name == null && notation == null) {
            throw new IllegalArgumentException("Pateikite bent vieną erdvės nustatymą.");
        }

        String trimmedName = null;
        if (name != null) {
            if (name.isBlank()) throw new IllegalArgumentException("Erdvės pavadinimas turi būti pateiktas.");
            trimmedName = name.trim();
            if (trimmedName.length() > 100) {
                throw new IllegalArgumentException("Erdvės pavadinimas negali viršyti 100 simbolių.");
            }
        }

        Workspace workspace = membership.getWorkspace();
        if (trimmedName != null) workspace.setName(trimmedName);
        if (notation != null) workspace.setNotation(notation);
        return WorkspaceResponse.from(membership);
    }

    public List<MemberResponse> getMembers(Long workspaceId, Long userId) {
        access.requireOwner(workspaceId, userId);
        return memberships.findAllByWorkspace_IdOrderById(workspaceId).stream().map(MemberResponse::from).toList();
    }

    @Transactional
    public MemberResponse addReader(Long workspaceId, Long userId, String email) {
        Workspace workspace = access.requireOwner(workspaceId, userId).getWorkspace();
        if (email == null || email.isBlank() || email.trim().length() > 254) {
            throw new IllegalArgumentException("Pateikite užsiregistravusio skaitytojo el. paštą.");
        }
        User reader = users.findByEmail(email.trim().toLowerCase(Locale.ROOT)).orElseThrow(() ->
                new LibraryException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Paskyra su šiuo el. paštu nerasta."));
        if (memberships.findByWorkspace_IdAndUser_Id(workspaceId, reader.getId()).isPresent()) {
            throw duplicateMembership();
        }

        try {
            return MemberResponse.from(memberships.saveAndFlush(new WorkspaceMembership(reader, workspace, WorkspaceRole.READER)));
        } catch (DataIntegrityViolationException exception) {
            if (exception.getMostSpecificCause().getMessage().contains("uk_workspace_memberships_workspace_user")) {
                throw duplicateMembership();
            }
            throw exception;
        }
    }

    @Transactional
    public void removeReader(Long workspaceId, Long userId, Long membershipId) {
        access.requireOwner(workspaceId, userId);
        WorkspaceMembership membership = memberships.findByIdAndWorkspace_Id(membershipId, workspaceId).orElseThrow(() ->
                new LibraryException(HttpStatus.NOT_FOUND, "MEMBERSHIP_NOT_FOUND", "Narystė nerasta."));
        if (membership.getRole() == WorkspaceRole.OWNER) {
            throw new LibraryException(HttpStatus.CONFLICT, "OWNER_REQUIRED", "Savininko negalima pašalinti iš jo erdvės.");
        }
        memberships.delete(membership);
    }

    private LibraryException duplicateMembership() {
        return new LibraryException(HttpStatus.CONFLICT, "MEMBERSHIP_EXISTS", "Šis naudotojas jau turi prieigą prie erdvės.");
    }
}
