package org.example.controller;

import org.example.workspace.WorkspaceTranspositionService;
import org.example.workspace.WorkspaceTranspositionService.TranspositionResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workspaces/{workspaceId}")
public class TranspositionController {
    private final WorkspaceTranspositionService transposition;

    public TranspositionController(WorkspaceTranspositionService transposition) { this.transposition = transposition; }

    @PostMapping("/transpose")
    public TranspositionResponse bySteps(@PathVariable Long workspaceId, @RequestBody StepRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        if (request == null) throw new IllegalArgumentException("Pateikite transponavimo duomenis.");
        return transposition.bySteps(workspaceId, Long.valueOf(jwt.getSubject()), request.progression(), request.steps());
    }

    @PostMapping("/transpose-by-key")
    public TranspositionResponse byKey(@PathVariable Long workspaceId, @RequestBody KeyRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (request == null) throw new IllegalArgumentException("Pateikite transponavimo duomenis.");
        return transposition.byKey(workspaceId, Long.valueOf(jwt.getSubject()), request.progression(), request.startKey(), request.endKey());
    }

    @PostMapping("/songs/{songId}/transpose")
    public TranspositionResponse savedSong(@PathVariable Long workspaceId, @PathVariable Long songId, @RequestBody SavedSongRequest request,
                                           @AuthenticationPrincipal Jwt jwt) {
        if (request == null) throw new IllegalArgumentException("Pateikite tikslinę tonaciją.");
        return transposition.savedSong(workspaceId, Long.valueOf(jwt.getSubject()), songId, request.endKey());
    }

    @PostMapping("/songs/{songId}/transpose-preferred")
    public TranspositionResponse preferredSong(@PathVariable Long workspaceId, @PathVariable Long songId, @AuthenticationPrincipal Jwt jwt) {
        return transposition.preferredSong(workspaceId, Long.valueOf(jwt.getSubject()), songId);
    }

    public record StepRequest(String progression, Integer steps) { }
    public record KeyRequest(String progression, String startKey, String endKey) { }
    public record SavedSongRequest(String endKey) { }
}
