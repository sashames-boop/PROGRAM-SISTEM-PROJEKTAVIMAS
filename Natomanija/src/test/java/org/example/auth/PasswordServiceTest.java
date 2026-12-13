package org.example.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordServiceTest {

    private final PasswordService passwordService =
            new PasswordService(new PasswordConfiguration().passwordEncoder());

    @Test
    void saltedHashesOnlyMatchTheOriginalPasswordIncludingSpaces() {
        String password = " ManoSlaptazodis! ";
        String firstHash = passwordService.hash(password);
        String secondHash = passwordService.hash(password);

        assertNotEquals(password, firstHash);
        assertNotEquals(firstHash, secondHash);
        assertTrue(passwordService.matches(password, firstHash));
        assertTrue(passwordService.matches(password, secondHash));
        assertFalse(passwordService.matches(password.trim(), firstHash));
        assertFalse(passwordService.matches("KitasSlaptazodis!", firstHash));
    }

    @Test
    void missingBlankOrShortPasswordsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> passwordService.hash(null));
        assertThrows(IllegalArgumentException.class, () -> passwordService.hash(""));
        assertThrows(IllegalArgumentException.class, () -> passwordService.hash("        "));
        assertThrows(IllegalArgumentException.class, () -> passwordService.hash("12345"));
        assertTrue(passwordService.matches("123456", passwordService.hash("123456")));
    }

    @Test
    void bcryptLimitIsMeasuredInUtf8BytesWithoutTruncatingPasswords() {
        String passwordAtLimit = "ą".repeat(36);
        String hash = passwordService.hash(passwordAtLimit);

        assertTrue(passwordService.matches(passwordAtLimit, hash));
        assertThrows(IllegalArgumentException.class,
                () -> passwordService.hash(passwordAtLimit + "ą"));
        assertFalse(passwordService.matches(passwordAtLimit + "ą", hash));
    }

    @Test
    void missingOrInvalidStoredHashDoesNotAuthenticate() {
        assertFalse(passwordService.matches("ManoSlaptazodis!", null));
        assertFalse(passwordService.matches("ManoSlaptazodis!", ""));
        assertFalse(passwordService.matches("ManoSlaptazodis!", "{unknown}invalid"));
        assertFalse(passwordService.matches(null, "invalid"));
    }
}
