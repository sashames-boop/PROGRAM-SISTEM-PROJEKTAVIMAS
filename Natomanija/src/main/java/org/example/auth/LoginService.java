package org.example.auth;

import org.example.library.User;
import org.example.library.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class LoginService {

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final String dummyPasswordHash;

    public LoginService(UserRepository userRepository, PasswordService passwordService) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.dummyPasswordHash = passwordService.hash(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public UserResponse authenticate(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new InvalidCredentialsException();
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        String storedHash = user == null ? null : user.getPasswordHash();
        boolean hasStoredPassword = storedHash != null && !storedHash.isBlank();

        // BCrypt patikros nepraleidžiame ir neradę paskyros su slaptažodžiu.
        boolean passwordMatches = passwordService.matches(
                password, hasStoredPassword ? storedHash : dummyPasswordHash);

        if (user == null || !hasStoredPassword || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        return UserResponse.from(user);
    }
}
