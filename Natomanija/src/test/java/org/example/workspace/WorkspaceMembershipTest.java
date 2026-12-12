package org.example.workspace;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.example.library.IntrumentType;
import org.example.library.User;
import org.example.library.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class WorkspaceMembershipTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipRepository membershipRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void sameUserCanHaveDifferentRolesInDifferentWorkspaces() {
        User userA = createUser("Naudotojas A");
        User userB = createUser("Naudotojas B");
        Workspace workspaceA = workspaceRepository.save(new Workspace("A biblioteka"));
        Workspace workspaceB = workspaceRepository.save(
                new Workspace("B biblioteka", OutputNotation.FLATS));

        membershipRepository.save(new WorkspaceMembership(userA, workspaceA, WorkspaceRole.OWNER));
        membershipRepository.save(new WorkspaceMembership(userB, workspaceB, WorkspaceRole.OWNER));
        membershipRepository.save(new WorkspaceMembership(userA, workspaceB, WorkspaceRole.READER));

        Long userAId = userA.getId();
        Long userBId = userB.getId();
        Long workspaceAId = workspaceA.getId();
        Long workspaceBId = workspaceB.getId();
        entityManager.flush();
        entityManager.clear();

        WorkspaceMembership ownMembership = membershipRepository
                .findByWorkspace_IdAndUser_Id(workspaceAId, userAId).orElseThrow();
        WorkspaceMembership sharedMembership = membershipRepository
                .findByWorkspace_IdAndUser_Id(workspaceBId, userAId).orElseThrow();

        assertEquals(WorkspaceRole.OWNER, ownMembership.getRole());
        assertEquals(WorkspaceRole.READER, sharedMembership.getRole());
        assertEquals(OutputNotation.SHARPS, ownMembership.getWorkspace().getNotation());
        assertEquals(OutputNotation.FLATS, sharedMembership.getWorkspace().getNotation());
        assertEquals(2, membershipRepository.findAllByUser_Id(userAId).size());
        assertTrue(membershipRepository.findByWorkspace_IdAndUser_Id(workspaceAId, userBId).isEmpty());
    }

    @Test
    void databaseRejectsDuplicateMembershipForTheSameUserAndWorkspace() {
        User user = createUser("Savininkas");
        Workspace workspace = workspaceRepository.save(new Workspace("Biblioteka"));
        membershipRepository.saveAndFlush(new WorkspaceMembership(user, workspace, WorkspaceRole.OWNER));

        assertThrows(DataIntegrityViolationException.class, () ->
                membershipRepository.saveAndFlush(
                        new WorkspaceMembership(user, workspace, WorkspaceRole.READER)));
    }

    private User createUser(String name) {
        return userRepository.save(new User(
                name,
                "membership-test-" + UUID.randomUUID() + "@example.com",
                null,
                IntrumentType.PIANO));
    }
}
