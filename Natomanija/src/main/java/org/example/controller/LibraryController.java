package org.example.controller;

import org.example.library.SongRequest;
import org.example.library.SongResponse;
import org.example.library.LibraryService;
import org.example.library.ScoreService;
import org.example.library.LearningStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ContentDisposition;
import org.springframework.http.CacheControl;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/workspaces/{workspaceId}/songs")
public class LibraryController {
    private final LibraryService library;
    private final ScoreService scores;

    public LibraryController(LibraryService library, ScoreService scores) { this.library = library; this.scores = scores; }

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

    @PutMapping(value = "/{songId}/score", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SongResponse replaceScore(@PathVariable Long workspaceId, @PathVariable Long songId, @RequestParam("file") MultipartFile file, @AuthenticationPrincipal Jwt jwt) {
        return scores.replace(workspaceId, Long.valueOf(jwt.getSubject()), songId, file);
    }

    @GetMapping("/{songId}/score")
    public ResponseEntity<byte[]> getScore(@PathVariable Long workspaceId, @PathVariable Long songId, @AuthenticationPrincipal Jwt jwt) {
        ScoreService.ScoreFile score = scores.read(workspaceId, Long.valueOf(jwt.getSubject()), songId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(score.filename(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").body(score.contents());
    }

    @DeleteMapping("/{songId}/score")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeScore(@PathVariable Long workspaceId, @PathVariable Long songId, @AuthenticationPrincipal Jwt jwt) {
        scores.remove(workspaceId, Long.valueOf(jwt.getSubject()), songId);
    }

    @PutMapping("/{songId}/progress")
    public SongResponse updateProgress(@PathVariable Long workspaceId, @PathVariable Long songId, @RequestBody ProgressRequest request, @AuthenticationPrincipal Jwt jwt) {
        if (request == null) throw new IllegalArgumentException("Pateikite mokymosi būseną.");
        return library.updateProgress(workspaceId, Long.valueOf(jwt.getSubject()), songId, request.status());
    }

    @DeleteMapping("/{songId}/progress")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearProgress(@PathVariable Long workspaceId, @PathVariable Long songId, @AuthenticationPrincipal Jwt jwt) {
        library.clearProgress(workspaceId, Long.valueOf(jwt.getSubject()), songId);
    }

    public record ProgressRequest(LearningStatus status) { }

    @DeleteMapping("/{songId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSong(@PathVariable Long workspaceId, @PathVariable Long songId, @AuthenticationPrincipal Jwt jwt) {
        library.deleteSong(workspaceId, Long.valueOf(jwt.getSubject()), songId);
    }
}
