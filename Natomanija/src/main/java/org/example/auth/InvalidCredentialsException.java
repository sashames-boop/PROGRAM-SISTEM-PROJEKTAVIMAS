package org.example.auth;

public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Neteisingas el. paštas arba slaptažodis.");
    }
}
