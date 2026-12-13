package org.example.workspace;

public record WorkspaceResponse(Long id, String name, WorkspaceRole role, OutputNotation outputNotation) {

    public static WorkspaceResponse from(WorkspaceMembership membership) {
        Workspace workspace = membership.getWorkspace();
        return new WorkspaceResponse(workspace.getId(), workspace.getName(), membership.getRole(), workspace.getNotation());
    }
}
