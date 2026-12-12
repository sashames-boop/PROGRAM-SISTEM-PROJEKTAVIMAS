package org.example.auth;

import jakarta.validation.ConstraintViolationException;
import org.example.library.IntrumentType;
import org.example.library.User;
import org.example.library.UserRepository;
import org.example.workspace.OutputNotation;
import org.example.workspace.Workspace;
import org.example.workspace.WorkspaceMembership;
import org.example.workspace.WorkspaceMembershipRepository;
import org.example.workspace.WorkspaceRepository;
import org.example.workspace.WorkspaceRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
// Testų neapgaubiame @Transactional: tikriname pačios paslaugos commit ir rollback.
class RegistrationServiceTest {

    private static final String PASSWORD = "ManoSlaptazodis!";

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private PasswordService passwordService;

    @MockitoSpyBean
    private UserRepository userRepository;

    @MockitoSpyBean
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipRepository membershipRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<String> testEmails = new ArrayList<>();

    @AfterEach
    void removeTestAccounts() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (String email : testEmails) {
                userRepository.findByEmail(email).ifPresent(user -> {
                    List<WorkspaceMembership> memberships = membershipRepository.findAllByUser_Id(user.getId());
                    List<Workspace> ownedWorkspaces = memberships.stream()
                            .filter(membership -> membership.getRole() == WorkspaceRole.OWNER)
                            .map(WorkspaceMembership::getWorkspace)
                            .toList();

                    membershipRepository.deleteAll(memberships);
                    membershipRepository.flush();
                    workspaceRepository.deleteAll(ownedWorkspaces);
                    workspaceRepository.flush();
                    userRepository.delete(user);
                });
            }
        });
    }

    @Test
    void registrationCreatesAccountWorkspaceAndOwnerMembership() {
        String email = uniqueEmail();
        UserResponse response = registrationService.register(
                "  Muzikantas  ", "  " + email.toUpperCase(Locale.ROOT) + "  ",
                PASSWORD, IntrumentType.PIANO);

        assertNotNull(response.id());
        assertEquals("Muzikantas", response.name());
        assertEquals(email, response.email());
        assertEquals(IntrumentType.PIANO, response.instrument());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            User stored = userRepository.findByEmail(email).orElseThrow();
            assertEquals(response.id(), stored.getId());
            assertTrue(passwordService.matches(PASSWORD, stored.getPasswordHash()));

            List<WorkspaceMembership> memberships = membershipRepository.findAllByUser_Id(stored.getId());
            assertEquals(1, memberships.size());
            WorkspaceMembership membership = memberships.getFirst();
            assertEquals(WorkspaceRole.OWNER, membership.getRole());
            assertEquals("Mano biblioteka", membership.getWorkspace().getName());
            assertEquals(OutputNotation.SHARPS, membership.getWorkspace().getNotation());
        });
    }

    @Test
    void duplicateNormalizedEmailDoesNotCreateAnotherWorkspace() {
        String email = uniqueEmail();
        register(email);
        RowCounts before = rowCounts();

        assertThrows(EmailAlreadyUsedException.class, () ->
                register("  " + email.toUpperCase(Locale.ROOT) + "  "));

        assertEquals(before, rowCounts());
    }

    @Test
    void databaseStillRejectsDuplicateEmailIfAvailabilityCheckMissesIt() {
        String email = uniqueEmail();
        register(email);
        RowCounts before = rowCounts();
        doReturn(false).when(userRepository).existsByEmail(email);

        EmailAlreadyUsedException error = assertThrows(EmailAlreadyUsedException.class, () -> register(email));

        assertInstanceOf(DataIntegrityViolationException.class, error.getCause());
        assertEquals(before, rowCounts());
    }

    @Test
    void invalidEmailDoesNotCreateAccountWorkspaceOrMembership() {
        RowCounts before = rowCounts();

        assertThrows(ConstraintViolationException.class, () -> register("ne-el-pastas"));

        assertEquals(before, rowCounts());
    }

    @Test
    void blankNameDoesNotCreateAccountWorkspaceOrMembership() {
        String email = uniqueEmail();
        RowCounts before = rowCounts();

        assertThrows(ConstraintViolationException.class, () ->
                registrationService.register("   ", email, PASSWORD, null));

        assertEquals(before, rowCounts());
    }

    @Test
    void invalidPasswordDoesNotCreateAccountWorkspaceOrMembership() {
        String email = uniqueEmail();
        RowCounts before = rowCounts();

        assertThrows(IllegalArgumentException.class, () ->
                registrationService.register("Muzikantas", email, "trumpas", null));

        assertEquals(before, rowCounts());
    }

    @Test
    void workspaceFailureRollsBackAlreadyInsertedUser() {
        String email = uniqueEmail();
        RowCounts before = rowCounts();
        RuntimeException failure = new RuntimeException("Simuliuotas erdvės kūrimo sutrikimas");
        doThrow(failure).when(workspaceRepository).save(any(Workspace.class));

        RuntimeException thrown = assertThrows(RuntimeException.class, () -> register(email));

        assertSame(failure, thrown);
        assertTrue(userRepository.findByEmail(email).isEmpty());
        assertEquals(before, rowCounts());
    }

    private UserResponse register(String email) {
        return registrationService.register("Muzikantas", email, PASSWORD, null);
    }

    private String uniqueEmail() {
        String email = "registration-test-" + UUID.randomUUID() + "@example.com";
        testEmails.add(email);
        return email;
    }

    private RowCounts rowCounts() {
        return new RowCounts(userRepository.count(), workspaceRepository.count(), membershipRepository.count());
    }

    private record RowCounts(long users, long workspaces, long memberships) {
    }
}
