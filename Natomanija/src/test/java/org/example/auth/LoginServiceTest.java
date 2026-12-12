package org.example.auth;

import jakarta.persistence.EntityManager;
import org.example.library.IntrumentType;
import org.example.library.User;
import org.example.library.UserRepository;
import org.example.workspace.WorkspaceMembershipRepository;
import org.example.workspace.WorkspaceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class LoginServiceTest {

    private static final String PASSWORD = " ManoSlaptazodis! ";
    private static final String INVALID_CREDENTIALS = "Neteisingas el. paštas arba slaptažodis.";

    @Autowired
    private LoginService loginService;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipRepository membershipRepository;

    @Autowired
    private EntityManager entityManager;

    private String email;
    private UserResponse registeredUser;

    @BeforeEach
    void createTestAccount() {
        email = "login-test-" + UUID.randomUUID() + "@example.com";
        registeredUser = registrationService.register(
                "Prisijungimo testas", email, PASSWORD, IntrumentType.GUITAR);
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void registeredAccountAuthenticatesWithNormalizedEmailWithoutChangingData() {
        String originalHash = userRepository.findById(registeredUser.id()).orElseThrow().getPasswordHash();
        RowCounts before = rowCounts();

        UserResponse response = loginService.authenticate(
                "  " + email.toUpperCase(Locale.ROOT) + "  ", PASSWORD);

        assertEquals(registeredUser, response);
        assertEquals(before, rowCounts());
        entityManager.clear();
        User unchanged = userRepository.findById(registeredUser.id()).orElseThrow();
        assertEquals(originalHash, unchanged.getPasswordHash());
        assertEquals(registeredUser, UserResponse.from(unchanged));
    }

    @Test
    void unknownEmailAndWrongPasswordReturnTheSameErrorWithoutCreatingData() {
        String unknownEmail = "unknown-login-" + UUID.randomUUID() + "@example.com";
        RowCounts before = rowCounts();

        InvalidCredentialsException wrongPassword = assertRejected(email, "KitasSlaptazodis!");
        InvalidCredentialsException unknownUser = assertRejected(unknownEmail, PASSWORD);

        assertEquals(wrongPassword.getMessage(), unknownUser.getMessage());
        assertTrue(userRepository.findByEmail(unknownEmail).isEmpty());
        assertEquals(before, rowCounts());
    }

    @Test
    void passwordSpacesAreSignificant() {
        assertRejected(email, PASSWORD.trim());
        assertEquals(registeredUser, loginService.authenticate(email, PASSWORD));
    }

    @Test
    void missingBlankOrInvalidCredentialsAreRejected() {
        assertRejected(null, PASSWORD);
        assertRejected("", PASSWORD);
        assertRejected("   ", PASSWORD);
        assertRejected("ne-el-pastas", PASSWORD);
        assertRejected(email, null);
        assertRejected(email, "");
        assertRejected(email, "        ");
    }

    @Test
    void accountWithoutStoredPasswordCannotAuthenticate() {
        for (String missingHash : Arrays.asList(null, "", "   ")) {
            replaceStoredHash(missingHash);

            assertRejected(email, PASSWORD);
        }
    }

    @Test
    void accountWithUnsupportedOrMalformedHashCannotAuthenticate() {
        for (String invalidHash : List.of("{unknown}invalid", "{bcrypt}invalid")) {
            replaceStoredHash(invalidHash);

            assertRejected(email, PASSWORD);
        }
    }

    @Test
    void passwordBeyondBcryptByteLimitIsRejectedEvenWhenItsPrefixMatches() {
        String passwordAtLimit = "ą".repeat(36);
        String limitEmail = "login-limit-test-" + UUID.randomUUID() + "@example.com";
        UserResponse limitUser = registrationService.register(
                "Slaptažodžio ribos testas", limitEmail, passwordAtLimit, null);
        entityManager.flush();
        entityManager.clear();

        assertEquals(limitUser, loginService.authenticate(limitEmail, passwordAtLimit));
        assertRejected(limitEmail, passwordAtLimit + "ą");
    }

    private InvalidCredentialsException assertRejected(String inputEmail, String password) {
        InvalidCredentialsException error = assertThrows(InvalidCredentialsException.class,
                () -> loginService.authenticate(inputEmail, password));
        assertEquals(INVALID_CREDENTIALS, error.getMessage());
        return error;
    }

    private void replaceStoredHash(String hash) {
        User user = userRepository.findById(registeredUser.id()).orElseThrow();
        user.setPasswordHash(hash);
        userRepository.flush();
        entityManager.clear();
    }

    private RowCounts rowCounts() {
        return new RowCounts(userRepository.count(), workspaceRepository.count(), membershipRepository.count());
    }

    private record RowCounts(long users, long workspaces, long memberships) {
    }
}
