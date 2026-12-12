package org.example.auth;

import org.example.library.IntrumentType;
import org.example.library.User;

public record UserResponse(Long id, String name, String email, IntrumentType instrument) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getInstrument());
    }
}
