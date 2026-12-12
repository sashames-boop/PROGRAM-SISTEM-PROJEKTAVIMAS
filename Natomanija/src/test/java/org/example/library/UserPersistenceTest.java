package org.example.library;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolationException;
import org.example.auth.PasswordService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class UserPersistenceTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordService passwordService;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void userStoresNormalizedEmailAndHashWithoutExposingHashInJson() {
        String email = uniqueEmail();
        String password = "ManoSlaptazodis!";
        userRepository.saveAndFlush(new User(
                "  Muzikantas  ", "  " + email.toUpperCase(Locale.ROOT) + "  ",
                passwordService.hash(password), IntrumentType.PIANO));
        entityManager.clear();

        User stored = userRepository.findByEmail(email).orElseThrow();
        assertEquals("Muzikantas", stored.getName());
        assertEquals(email, stored.getEmail());
        assertNotEquals(password, stored.getPasswordHash());
        assertTrue(passwordService.matches(password, stored.getPasswordHash()));

        var json = JsonMapper.builder().build().valueToTree(stored);
        assertFalse(json.has("passwordHash"));
        assertFalse(json.has("password"));
    }

    @Test
    void databaseRejectsDuplicateNormalizedEmail() {
        String email = uniqueEmail();
        userRepository.saveAndFlush(new User("Pirmas", email, null, IntrumentType.PIANO));

        assertThrows(DataIntegrityViolationException.class, () ->
                userRepository.saveAndFlush(new User(
                        "Antras", "  " + email.toUpperCase(Locale.ROOT) + "  ",
                        null, IntrumentType.PIANO)));
    }

    @Test
    void invalidEmailIsRejectedWhenSavingUser() {
        assertThrows(ConstraintViolationException.class, () ->
                userRepository.saveAndFlush(new User(
                        "Muzikantas", "netinkamas-adresas", null, IntrumentType.PIANO)));
    }

    private String uniqueEmail() {
        return "user-test-" + UUID.randomUUID() + "@example.com";
    }
}
