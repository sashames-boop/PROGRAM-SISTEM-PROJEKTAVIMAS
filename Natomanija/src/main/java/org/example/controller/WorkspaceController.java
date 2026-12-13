package org.example.controller;

import org.example.workspace.MemberResponse;
import org.example.workspace.OutputNotation;
import org.example.workspace.WorkspaceResponse;
import org.example.workspace.WorkspaceService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/workspaces")
public class WorkspaceController {
    private final WorkspaceService workspaces;

    public WorkspaceController(WorkspaceService workspaces) { this.workspaces = workspaces; }

    @GetMapping
    public List<WorkspaceResponse> getWorkspaces(@AuthenticationPrincipal Jwt jwt) {
        return workspaces.getWorkspaces(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/{workspaceId}")
    public WorkspaceResponse getWorkspace(@PathVariable Long workspaceId, @AuthenticationPrincipal Jwt jwt) {
        return workspaces.getWorkspace(workspaceId, Long.valueOf(jwt.getSubject()));
    }

    @PatchMapping("/{workspaceId}")
    public WorkspaceResponse updateSettings(@PathVariable Long workspaceId, @RequestBody WorkspaceSettingsRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (request == null) throw new IllegalArgumentException("Pateikite erdvės nustatymus.");
        return workspaces.updateSettings(workspaceId, Long.valueOf(jwt.getSubject()), request.name(), request.outputNotation(), request.preferredKeys());
    }

    @GetMapping("/{workspaceId}/members")
    public List<MemberResponse> getMembers(@PathVariable Long workspaceId, @AuthenticationPrincipal Jwt jwt) {
        return workspaces.getMembers(workspaceId, Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/{workspaceId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse addReader(@PathVariable Long workspaceId, @RequestBody AddReaderRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (request == null) throw new IllegalArgumentException("Pateikite skaitytojo el. paštą.");
        return workspaces.addReader(workspaceId, Long.valueOf(jwt.getSubject()), request.email());
    }

    @DeleteMapping("/{workspaceId}/members/{membershipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeReader(@PathVariable Long workspaceId, @PathVariable Long membershipId, @AuthenticationPrincipal Jwt jwt) {
        workspaces.removeReader(workspaceId, Long.valueOf(jwt.getSubject()), membershipId);
    }


    public record WorkspaceSettingsRequest(String name, OutputNotation outputNotation, List<String> preferredKeys) { }

    public record AddReaderRequest(String email) { }
}
