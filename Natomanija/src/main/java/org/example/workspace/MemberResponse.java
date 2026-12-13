package org.example.workspace;

public record MemberResponse(Long membershipId, String name, String email, WorkspaceRole role) {

    public static MemberResponse from(WorkspaceMembership membership) {
        return new MemberResponse(membership.getId(), membership.getUser().getName(), membership.getUser().getEmail(), membership.getRole());
    }
}
