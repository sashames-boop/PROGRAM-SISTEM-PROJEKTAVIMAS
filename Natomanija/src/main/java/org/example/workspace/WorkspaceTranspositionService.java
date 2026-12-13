package org.example.workspace;

import org.example.controller.LibraryException;
import org.example.library.LibraryService;
import org.example.library.SongResponse;
import org.example.transposition.Transposition;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@Transactional(readOnly = true)
public class WorkspaceTranspositionService {
    private final WorkspaceAccess access;
    private final LibraryService library;
    private final WorkspaceMembershipRepository memberships;
    private final Transposition transposition = new Transposition();

    public WorkspaceTranspositionService(WorkspaceAccess access, LibraryService library, WorkspaceMembershipRepository memberships) {
        this.access = access;
        this.library = library;
        this.memberships = memberships;
    }

    public TranspositionResponse bySteps(Long workspaceId, Long userId, String progression, Integer steps) {
        OutputNotation notation = access.requireMember(workspaceId, userId).getWorkspace().getNotation();

        if (steps == null) throw new IllegalArgumentException("Pateikite poslinkį pustoniais.");
        validateProgression(progression);

        String result = transposition.transposeByStep(progression, Math.floorMod(steps, 12));
        return new TranspositionResponse(null, null, steps, notation, notation.format(result));
    }

    public TranspositionResponse byKey(Long workspaceId, Long userId, String progression, String startKey, String endKey) {
        OutputNotation notation = access.requireMember(workspaceId, userId).getWorkspace().getNotation();
        return transpose(progression, startKey, endKey, notation);
    }

    public TranspositionResponse savedSong(Long workspaceId, Long userId, Long songId, String endKey) {
        OutputNotation notation = access.requireMember(workspaceId, userId).getWorkspace().getNotation();
        SongResponse song = library.getSong(workspaceId, userId, songId);

        requireTransposable(song);
        return transpose(song.progression(), song.originalKey(), endKey, notation);
    }

    public TranspositionResponse preferredSong(Long workspaceId, Long userId, Long songId) {
        OutputNotation notation = access.requireMember(workspaceId, userId).getWorkspace().getNotation();
        SongResponse song = library.getSong(workspaceId, userId, songId);
        requireTransposable(song);

        Workspace personalWorkspace = memberships.findByUser_IdAndRole(userId, WorkspaceRole.OWNER).orElseThrow(() ->
                new LibraryException(HttpStatus.CONFLICT, "PERSONAL_WORKSPACE_NOT_FOUND", "Nepavyko rasti jūsų asmeninės erdvės.")).getWorkspace();
        String start = canonicalKey(song.originalKey());
        String target = nearestPreferredKey(start, personalWorkspace.getPreferredKeys());
        return transpose(song.progression(), start, target, notation);
    }

    private String nearestPreferredKey(String start, Set<String> keys) {
        String nearest = null;
        int bestSteps = 0;
        for (String candidate : keys) {
            if (start.endsWith("m") != candidate.endsWith("m")) continue;
            int steps = transposition.transpositionIndex(start, candidate);
            if (nearest == null || Math.abs(steps) < Math.abs(bestSteps) ||
                    (Math.abs(steps) == Math.abs(bestSteps) && steps > bestSteps)) {
                nearest = candidate;
                bestSteps = steps;
            }
        }
        if (nearest == null) {
            throw new LibraryException(HttpStatus.CONFLICT, "NO_PREFERRED_KEY",
                    "Savo erdvės nustatymuose pasirinkite bent vieną sau patogią tonaciją arba transponuokite rankiniu būdu.");
        }
        return nearest;
    }

    private void requireTransposable(SongResponse song) {
        if (song.originalKey() == null || song.progression() == null) {
            throw new LibraryException(HttpStatus.CONFLICT, "SONG_NOT_TRANSPOSABLE", "Pridėkite pradinę tonaciją ir akordus.");
        }
    }

    private TranspositionResponse transpose(String progression, String startKey, String endKey, OutputNotation notation) {
        validateProgression(progression);
        String start = canonicalKey(startKey);
        String end = canonicalKey(endKey);
        String result = transposition.transpose(start, end, progression);
        return new TranspositionResponse(notation.format(start), notation.format(end),
                transposition.transpositionIndex(start, end), notation, notation.format(result));
    }

    private String canonicalKey(String key) {
        if (key == null || key.isBlank() || key.trim().length() > 3) {
            throw new IllegalArgumentException("Pateikite tinkamą tonaciją.");
        }
        return transposition.transposeByStep(key.trim(), 0);
    }

    private void validateProgression(String progression) {
        if (progression == null || progression.isBlank() || progression.length() > 1000) {
            throw new IllegalArgumentException("Pateikite akordų seką iki 1000 simbolių.");
        }
    }

    public record TranspositionResponse(String startKey, String endKey, int semitones, OutputNotation notation, String progression) { }
}
