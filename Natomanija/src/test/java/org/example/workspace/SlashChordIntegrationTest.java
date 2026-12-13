package org.example.workspace;

import org.example.auth.RegistrationService;
import org.example.auth.UserResponse;
import org.example.controller.LibraryException;
import org.example.library.LibraryService;
import org.example.library.SongRequest;
import org.example.library.SongResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class SlashChordIntegrationTest {
    @Autowired private RegistrationService registration;
    @Autowired private WorkspaceService workspaces;
    @Autowired private LibraryService library;
    @Autowired private WorkspaceTranspositionService transposition;

    private UserResponse owner;
    private UserResponse reader;
    private Long workspaceId;
    private Long readerWorkspaceId;

    @BeforeEach
    void prepareOwnAccounts() {
        owner = registration.register("Savininkas", UUID.randomUUID() + "@example.com", "SlashTest!", null);
        reader = registration.register("Skaitytojas", UUID.randomUUID() + "@example.com", "SlashTest!", null);
        workspaceId = workspaces.getWorkspaces(owner.id()).getFirst().id();
        readerWorkspaceId = workspaces.getWorkspaces(reader.id()).getFirst().id();
        workspaces.addReader(workspaceId, owner.id(), reader.email());
    }

    @Test
    void savesSlashChordsAndUsesExistingManualAndSavedSongFlows() {
        SongResponse song = library.addSong(workspaceId, owner.id(),
                new SongRequest("Naujas formatas", null, "C", "C/G Am/E F/C G/D", null));
        assertEquals("C/G Am/E F/C G/D", library.getSong(workspaceId, owner.id(), song.id()).progression());
        String expected = "D/A Bm/F# G/D A/E";
        assertEquals(expected, transposition.bySteps(workspaceId, owner.id(), song.progression(), 2).progression());
        assertEquals(expected, transposition.byKey(workspaceId, owner.id(), song.progression(), "C", "D").progression());
        assertEquals(expected, transposition.savedSong(workspaceId, reader.id(), song.id(), "D").progression());
        assertEquals(song.progression(), library.getSong(workspaceId, owner.id(), song.id()).progression());
        LibraryException denied = assertThrows(LibraryException.class, () -> library.updateSong(workspaceId, reader.id(), song.id(),
                new SongRequest("Negalima", null, "C", "C/G", null)));
        assertEquals(HttpStatus.FORBIDDEN, denied.getStatus());
    }

    @Test
    void preferredSongUsesReadersKeysAndWorkspaceFlatNotationForBothParts() {
        SongResponse song = library.addSong(workspaceId, owner.id(),
                new SongRequest("Asmeninis parinkimas", null, "C", "C/G Am/E", null));
        workspaces.changePreferredKeys(workspaceId, owner.id(), List.of("A"));
        workspaces.changePreferredKeys(readerWorkspaceId, reader.id(), List.of("D"));
        workspaces.changeOutputNotation(workspaceId, owner.id(), OutputNotation.FLATS);
        var result = transposition.preferredSong(workspaceId, reader.id(), song.id());
        assertEquals("D", result.endKey());
        assertEquals("D/A Bm/Gb", result.progression());
        assertEquals("C/G Am/E", library.getSong(workspaceId, owner.id(), song.id()).progression());
    }

    @Test
    void slashChordsStillCannotBeStoredOrSelectedAsKeys() {
        assertThrows(IllegalArgumentException.class, () -> library.addSong(workspaceId, owner.id(),
                new SongRequest("Netinkama tonacija", null, "C/G", "C/G", null)));
        assertThrows(IllegalArgumentException.class,
                () -> transposition.byKey(workspaceId, owner.id(), "C/G", "C", "D/A"));
        assertThrows(IllegalArgumentException.class,
                () -> workspaces.changePreferredKeys(workspaceId, owner.id(), List.of("C/G")));
    }
}
