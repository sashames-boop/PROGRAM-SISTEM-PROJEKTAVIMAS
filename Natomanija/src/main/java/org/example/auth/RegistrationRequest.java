package org.example.auth;

import org.example.library.IntrumentType;

public record RegistrationRequest(String name, String email, String password, IntrumentType instrument) {

    @Override
    public String toString() {
        return "RegistrationRequest[name=" + name + ", email=" + email + ", password=[REDACTED], instrument=" + instrument + "]";
    }
}
