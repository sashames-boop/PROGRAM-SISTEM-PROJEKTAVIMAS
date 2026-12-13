package org.example.workspace;

import jakarta.persistence.EntityManager;
import org.example.auth.RegistrationService;
import org.example.auth.UserResponse;
import org.example.controller.LibraryException;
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
class WorkspaceSettingsServiceTest {
    @Autowired private WorkspaceService service;
    @Autowired private RegistrationService registration;
    @Autowired private WorkspaceRepository workspaces;
    @Autowired private EntityManager entityManager;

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
}
