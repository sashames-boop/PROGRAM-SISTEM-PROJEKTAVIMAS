package org.example.auth;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.example.library.IntrumentType;
import org.example.library.User;
import org.example.library.UserRepository;
import org.example.workspace.Workspace;
import org.example.workspace.WorkspaceMembership;
import org.example.workspace.WorkspaceMembershipRepository;
import org.example.workspace.WorkspaceRepository;
import org.example.workspace.WorkspaceRole;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMembershipRepository membershipRepository;
    private final PasswordService passwordService;
    private final Validator validator;

    public RegistrationService(UserRepository userRepository, WorkspaceRepository workspaceRepository,
                               WorkspaceMembershipRepository membershipRepository, PasswordService passwordService, Validator validator) {
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.membershipRepository = membershipRepository;
        this.passwordService = passwordService;
        this.validator = validator;
    }

    @Transactional
    public UserResponse register(String name, String email, String password, IntrumentType instrument) {
        User user = new User(name, email, null, instrument);
        var violations = validator.validate(user);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new EmailAlreadyUsedException();
        }

        user.setPasswordHash(passwordService.hash(password));
        user = saveUser(user);

        Workspace workspace = workspaceRepository.save(new Workspace("Mano biblioteka"));
        membershipRepository.saveAndFlush(new WorkspaceMembership(user, workspace, WorkspaceRole.OWNER));

        return UserResponse.from(user);
    }

    private User saveUser(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            // DB apribojimas lieka būtinas, jei dvi registracijos vyksta vienu metu.
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                        && "uk_app_users_email".equals(violation.getConstraintName())) {
                    throw new EmailAlreadyUsedException(exception);
                }
            }
            throw exception;
        }
    }
}
