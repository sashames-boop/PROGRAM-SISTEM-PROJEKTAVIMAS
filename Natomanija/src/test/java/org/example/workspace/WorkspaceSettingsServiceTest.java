package org.example.workspace;

import jakarta.persistence.EntityManager;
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

import java.util.UUID;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class WorkspaceSettingsServiceTest {
    @Autowired private WorkspaceService service;
    @Autowired private RegistrationService registration;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private EntityManager entityManager;
    @Autowired private LibraryService library;

    private UserResponse owner;
    private UserResponse other;
    private Long workspaceId;
    private Long otherWorkspaceId;

    @BeforeEach
    void prepareOwnAccounts() {
        owner = registration.register("Savininkas", UUID.randomUUID() + "@example.com", "SettingsTest!", null);
        other = registration.register("Kitas naudotojas", UUID.randomUUID() + "@example.com", "SettingsTest!", null);
        workspaceId = service.getWorkspaces(owner.id()).getFirst().id();
        otherWorkspaceId = service.getWorkspaces(other.id()).getFirst().id();
    }

    @Test
    void ownerCanRenameOnlyTheirWorkspaceAndTheChangeIsStored() {
        WorkspaceResponse response = service.renameWorkspace(workspaceId, owner.id(), "  Gitaros kūriniai  ");

        assertEquals(workspaceId, response.id());
        assertEquals("Gitaros kūriniai", response.name());
        assertEquals(WorkspaceRole.OWNER, response.role());
        assertEquals(OutputNotation.SHARPS, response.outputNotation());

        // Išsiunčiame pakeitimus į DB ir skaitome iš naujo, ne iš to paties JPA objekto.
        entityManager.flush();
        entityManager.clear();
        assertEquals("Gitaros kūriniai", workspaces.findById(workspaceId).orElseThrow().getName());
        assertEquals("Mano biblioteka", workspaces.findById(otherWorkspaceId).orElseThrow().getName());
    }

    @Test
    void invalidNamesAreRejectedWithoutChangingStoredName() {
        for (String invalid : new String[]{null, "", " \t ", "a".repeat(101)}) {
            assertThrows(IllegalArgumentException.class, () -> service.renameWorkspace(workspaceId, owner.id(), invalid));
        }

        entityManager.flush();
        entityManager.clear();
        assertEquals("Mano biblioteka", workspaces.findById(workspaceId).orElseThrow().getName());
    }

    @Test
    void oneAndOneHundredCharacterNamesAreAcceptedAfterTrimming() {
        String longestName = "a".repeat(100);
        assertEquals(longestName, service.renameWorkspace(workspaceId, owner.id(), "  " + longestName + "  ").name());
        entityManager.flush();
        entityManager.clear();
        assertEquals(longestName, workspaces.findById(workspaceId).orElseThrow().getName());

        assertEquals("X", service.renameWorkspace(workspaceId, owner.id(), " X ").name());
        entityManager.flush();
        entityManager.clear();
        assertEquals("X", workspaces.findById(workspaceId).orElseThrow().getName());
    }

    @Test
    void readerCannotRenameSharedWorkspaceEvenWhenTheyOwnAnotherWorkspace() {
        service.addReader(workspaceId, owner.id(), other.email());

        LibraryException error = assertThrows(LibraryException.class, () ->
                service.renameWorkspace(workspaceId, other.id(), "Skaitytojo pakeitimas"));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        assertEquals("FORBIDDEN", error.getCode());
        entityManager.flush();
        entityManager.clear();
        assertEquals("Mano biblioteka", workspaces.findById(workspaceId).orElseThrow().getName());
    }

    @Test
    void ownerCanChangeNotationAndPersistItWithoutChangingOtherWorkspaceOrSong() {
        SongResponse original = library.addSong(workspaceId, owner.id(),
                new SongRequest("Originalas", null, "C#", "C# A#m F# G#", null));

        WorkspaceResponse response = service.changeOutputNotation(workspaceId, owner.id(), OutputNotation.FLATS);
        assertEquals(workspaceId, response.id());
        assertEquals("Mano biblioteka", response.name());
        assertEquals(WorkspaceRole.OWNER, response.role());
        assertEquals(OutputNotation.FLATS, response.outputNotation());

        entityManager.flush();
        entityManager.clear();
        assertEquals(OutputNotation.FLATS, workspaces.findById(workspaceId).orElseThrow().getNotation());
        assertEquals(OutputNotation.SHARPS, workspaces.findById(otherWorkspaceId).orElseThrow().getNotation());
        assertEquals(original, library.getSong(workspaceId, owner.id(), original.id()));

        service.changeOutputNotation(workspaceId, owner.id(), OutputNotation.SHARPS);
        entityManager.flush();
        entityManager.clear();
        assertEquals(OutputNotation.SHARPS, workspaces.findById(workspaceId).orElseThrow().getNotation());
        assertEquals(original, library.getSong(workspaceId, owner.id(), original.id()));
    }

    @Test
    void missingNotationIsRejectedWithoutReplacingTheStoredPreference() {
        service.changeOutputNotation(workspaceId, owner.id(), OutputNotation.FLATS);

        assertThrows(IllegalArgumentException.class, () -> service.changeOutputNotation(workspaceId, owner.id(), null));

        entityManager.flush();
        entityManager.clear();
        assertEquals(OutputNotation.FLATS, workspaces.findById(workspaceId).orElseThrow().getNotation());
    }

    @Test
    void readerSeesSharedNotationButCannotChangeIt() {
        service.addReader(workspaceId, owner.id(), other.email());
        service.changeOutputNotation(workspaceId, owner.id(), OutputNotation.FLATS);

        LibraryException error = assertThrows(LibraryException.class, () ->
                service.changeOutputNotation(workspaceId, other.id(), OutputNotation.SHARPS));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        assertEquals("FORBIDDEN", error.getCode());
        entityManager.flush();
        entityManager.clear();
        WorkspaceResponse shared = service.getWorkspace(workspaceId, other.id());
        assertEquals(WorkspaceRole.READER, shared.role());
        assertEquals(OutputNotation.FLATS, shared.outputNotation());
        assertEquals(OutputNotation.SHARPS, service.getWorkspace(otherWorkspaceId, other.id()).outputNotation());
    }

    @Test
    void nonMemberAndMissingWorkspaceCannotHaveTheirNotationChanged() {
        LibraryException inaccessible = assertThrows(LibraryException.class, () ->
                service.changeOutputNotation(workspaceId, other.id(), OutputNotation.FLATS));
        LibraryException missing = assertThrows(LibraryException.class, () ->
                service.changeOutputNotation(Long.MAX_VALUE, owner.id(), OutputNotation.FLATS));

        assertEquals(HttpStatus.NOT_FOUND, inaccessible.getStatus());
        assertEquals(inaccessible.getStatus(), missing.getStatus());
        assertEquals("WORKSPACE_NOT_FOUND", inaccessible.getCode());
        assertEquals(inaccessible.getCode(), missing.getCode());
        entityManager.flush();
        entityManager.clear();
        assertEquals(OutputNotation.SHARPS, workspaces.findById(workspaceId).orElseThrow().getNotation());
    }

    @Test
    void renamingWorkspacePreservesItsNotationPreference() {
        service.changeOutputNotation(workspaceId, owner.id(), OutputNotation.FLATS);

        WorkspaceResponse renamed = service.renameWorkspace(workspaceId, owner.id(), "Gitaros biblioteka");

        assertEquals(OutputNotation.FLATS, renamed.outputNotation());
        entityManager.flush();
        entityManager.clear();
        Workspace stored = workspaces.findById(workspaceId).orElseThrow();
        assertEquals("Gitaros biblioteka", stored.getName());
        assertEquals(OutputNotation.FLATS, stored.getNotation());
    }

    @Test
    void nonMemberAndUnknownWorkspaceReturnTheSameNotFoundError() {
        LibraryException inaccessible = assertThrows(LibraryException.class, () ->
                service.renameWorkspace(workspaceId, other.id(), "Svetimas pakeitimas"));
        LibraryException missing = assertThrows(LibraryException.class, () ->
                service.renameWorkspace(Long.MAX_VALUE, owner.id(), "Nerasta"));

        assertEquals(HttpStatus.NOT_FOUND, inaccessible.getStatus());
        assertEquals(inaccessible.getStatus(), missing.getStatus());
        assertEquals("WORKSPACE_NOT_FOUND", inaccessible.getCode());
        assertEquals(inaccessible.getCode(), missing.getCode());
        assertEquals(inaccessible.getMessage(), missing.getMessage());
        entityManager.flush();
        entityManager.clear();
        assertEquals("Mano biblioteka", workspaces.findById(workspaceId).orElseThrow().getName());
    }

    @Test
    void newWorkspaceHasNoPreferredKeys() {
        entityManager.flush();
        entityManager.clear();
        assertTrue(workspaces.findById(workspaceId).orElseThrow().getPreferredKeys().isEmpty());
    }

    @Test
    void preferredKeysAreNormalizedDeduplicatedAndStoredSeparatelyForEachWorkspace() {
        SongResponse original = library.addSong(workspaceId, owner.id(),
                new SongRequest("Originalas", null, "C", "C Am F G", null));
        service.updateSettings(workspaceId, owner.id(), "Gitaros biblioteka", OutputNotation.FLATS);

        Set<String> expected = Set.of("C", "Cm", "C#", "A#m", "G");
        assertEquals(expected, service.changePreferredKeys(workspaceId, owner.id(),
                List.of(" c ", "Cm", " Db ", "C#", "B♭m", "A#m", "G", "G")));

        entityManager.flush();
        entityManager.clear();
        Workspace stored = workspaces.findById(workspaceId).orElseThrow();
        assertEquals(expected, stored.getPreferredKeys());
        assertEquals("Gitaros biblioteka", stored.getName());
        assertEquals(OutputNotation.FLATS, stored.getNotation());
        assertTrue(workspaces.findById(otherWorkspaceId).orElseThrow().getPreferredKeys().isEmpty());
        assertEquals(original, library.getSong(workspaceId, owner.id(), original.id()));
    }

    @Test
    void allTwelveMajorAndMinorKeysCanBeStored() {
        Set<String> expected = new java.util.HashSet<>();
        for (String root : List.of("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")) {
            expected.add(root);
            expected.add(root + "m");
        }

        service.changePreferredKeys(workspaceId, owner.id(), expected);

        entityManager.flush();
        entityManager.clear();
        assertEquals(expected, workspaces.findById(workspaceId).orElseThrow().getPreferredKeys());
    }

    @Test
    void savingReplacesPreviousKeysAndEmptyCollectionClearsThem() {
        service.changePreferredKeys(workspaceId, owner.id(), List.of("C", "Am"));
        entityManager.flush();
        entityManager.clear();

        service.changePreferredKeys(workspaceId, owner.id(), List.of("D"));
        entityManager.flush();
        entityManager.clear();
        assertEquals(Set.of("D"), workspaces.findById(workspaceId).orElseThrow().getPreferredKeys());

        assertTrue(service.changePreferredKeys(workspaceId, owner.id(), List.of()).isEmpty());
        entityManager.flush();
        entityManager.clear();
        assertTrue(workspaces.findById(workspaceId).orElseThrow().getPreferredKeys().isEmpty());
    }

    @Test
    void invalidKeyAnywhereInCollectionDoesNotPartiallyReplaceSavedKeys() {
        service.changePreferredKeys(workspaceId, owner.id(), List.of("C", "Am"));
        for (String invalid : Arrays.asList(null, "", " \t ", "H", "C7", "C/G", "C D", "Am G", "C##", "Bm7", "A".repeat(100))) {
            assertThrows(IllegalArgumentException.class, () ->
                    service.changePreferredKeys(workspaceId, owner.id(), Arrays.asList("D", invalid)));
            entityManager.flush();
            entityManager.clear();
            assertEquals(Set.of("C", "Am"), workspaces.findById(workspaceId).orElseThrow().getPreferredKeys());
        }
        assertThrows(IllegalArgumentException.class, () -> service.changePreferredKeys(workspaceId, owner.id(), null));
        entityManager.flush();
        entityManager.clear();
        assertEquals(Set.of("C", "Am"), workspaces.findById(workspaceId).orElseThrow().getPreferredKeys());
    }

    @Test
    void readerCannotReplaceSharedKeysButCanChangeTheirOwnKeys() {
        service.addReader(workspaceId, owner.id(), other.email());
        service.changePreferredKeys(workspaceId, owner.id(), List.of("C", "Am"));

        LibraryException error = assertThrows(LibraryException.class, () ->
                service.changePreferredKeys(workspaceId, other.id(), List.of("D")));
        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        service.changePreferredKeys(otherWorkspaceId, other.id(), List.of("D", "Bm"));

        entityManager.flush();
        entityManager.clear();
        assertEquals(Set.of("C", "Am"), workspaces.findById(workspaceId).orElseThrow().getPreferredKeys());
        assertEquals(Set.of("D", "Bm"), workspaces.findById(otherWorkspaceId).orElseThrow().getPreferredKeys());
    }

    @Test
    void nonMemberAndUnknownWorkspaceCannotHavePreferredKeysChanged() {
        LibraryException inaccessible = assertThrows(LibraryException.class, () ->
                service.changePreferredKeys(workspaceId, other.id(), List.of("D")));
        LibraryException missing = assertThrows(LibraryException.class, () ->
                service.changePreferredKeys(Long.MAX_VALUE, owner.id(), List.of("D")));
        assertEquals(HttpStatus.NOT_FOUND, inaccessible.getStatus());
        assertEquals(inaccessible.getStatus(), missing.getStatus());
        assertEquals("WORKSPACE_NOT_FOUND", inaccessible.getCode());
        assertEquals(inaccessible.getCode(), missing.getCode());
    }

    @Test
    void changingNameOrNotationPreservesPreferredKeys() {
        service.changePreferredKeys(workspaceId, owner.id(), List.of("D", "Bm"));
        service.updateSettings(workspaceId, owner.id(), "Pervadinta", OutputNotation.FLATS);

        entityManager.flush();
        entityManager.clear();
        Workspace stored = workspaces.findById(workspaceId).orElseThrow();
        assertEquals(Set.of("D", "Bm"), stored.getPreferredKeys());
        assertEquals("Pervadinta", stored.getName());
        assertEquals(OutputNotation.FLATS, stored.getNotation());
    }
}
