package org.example.controller;

import org.example.library.SongRequest;
import org.example.library.SongResponse;
import org.example.library.LibraryService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/workspaces/{workspaceId}/songs")
public class LibraryController {
    private final LibraryService library;

    public LibraryController(LibraryService library) { this.library = library; }

    @GetMapping
    public List<SongResponse> getSongs(@PathVariable Long workspaceId, @RequestParam(defaultValue = "") String q, @AuthenticationPrincipal Jwt jwt) {
        return library.getSongs(workspaceId, Long.valueOf(jwt.getSubject()), q);
    }

    @GetMapping("/{songId}")
    public SongResponse getSong(@PathVariable Long workspaceId, @PathVariable Long songId, @AuthenticationPrincipal Jwt jwt) {
        return library.getSong(workspaceId, Long.valueOf(jwt.getSubject()), songId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SongResponse addSong(@PathVariable Long workspaceId, @RequestBody SongRequest request, @AuthenticationPrincipal Jwt jwt) {
        return library.addSong(workspaceId, Long.valueOf(jwt.getSubject()), request);
    }

    @PutMapping("/{songId}")
    public SongResponse updateSong(@PathVariable Long workspaceId, @PathVariable Long songId, @RequestBody SongRequest request, @AuthenticationPrincipal Jwt jwt) {
        return library.updateSong(workspaceId, Long.valueOf(jwt.getSubject()), songId, request);
    }

    @DeleteMapping("/{songId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSong(@PathVariable Long workspaceId, @PathVariable Long songId, @AuthenticationPrincipal Jwt jwt) {
        library.deleteSong(workspaceId, Long.valueOf(jwt.getSubject()), songId);
    }
}
