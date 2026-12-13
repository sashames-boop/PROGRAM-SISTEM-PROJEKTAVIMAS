package org.example.workspace;

import java.util.List;

public record WorkspaceResponse(Long id, String name, WorkspaceRole role, OutputNotation outputNotation,
                                List<String> preferredKeys) {

    public static WorkspaceResponse from(WorkspaceMembership membership) {
        Workspace workspace = membership.getWorkspace();
        return new WorkspaceResponse(workspace.getId(), workspace.getName(), membership.getRole(), workspace.getNotation(),
                workspace.getPreferredKeys().stream().sorted().toList());
    }
}
