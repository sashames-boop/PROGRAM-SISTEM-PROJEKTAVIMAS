package org.example.service;

import org.example.auth.RegistrationService;
import org.example.auth.UserResponse;
import org.example.controller.LibraryException;
import org.example.library.LibraryService;
import org.example.library.SongRequest;
import org.example.library.SongResponse;
import org.example.workspace.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class LibraryIsolationTest {
    @Autowired private LibraryService library;
    @Autowired private RegistrationService registration;
    @Autowired private WorkspaceService workspaces;
    private UserResponse owner;
    private UserResponse other;
    private Long workspaceId;
    private SongResponse song;

    @BeforeEach
    void prepareOwnFixtures() {
        owner = registration.register("Savininkas", UUID.randomUUID() + "@example.com", "TestoSlaptazodis!", null);
        other = registration.register("Kitas", UUID.randomUUID() + "@example.com", "TestoSlaptazodis!", null);
        workspaceId = workspaces.getWorkspaces(owner.id()).getFirst().id();
        song = library.addSong(workspaceId, owner.id(), new SongRequest("Originalas", null, "C", "C Am F G", null));
    }

    @Test
    void nonMemberCannotReadOtherWorkspaceSong() {
        assertEquals(song.id(), library.getSong(workspaceId, owner.id(), song.id()).id());
        LibraryException error = assertThrows(LibraryException.class, () -> library.getSong(workspaceId, other.id(), song.id()));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
    }

    @Test
    void readerCannotUpdateSongAndOriginalRemainsUnchanged() {
        workspaces.addReader(workspaceId, owner.id(), other.email());
        LibraryException error = assertThrows(LibraryException.class, () ->
                library.updateSong(workspaceId, other.id(), song.id(), new SongRequest("Pakeista", null, null, null, null)));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        assertEquals("Originalas", library.getSong(workspaceId, owner.id(), song.id()).title());
    }
}
