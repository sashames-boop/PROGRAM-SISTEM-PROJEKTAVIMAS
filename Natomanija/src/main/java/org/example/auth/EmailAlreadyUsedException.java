package org.example.auth;

public class EmailAlreadyUsedException extends RuntimeException {

    public EmailAlreadyUsedException() {
        this(null);
    }

    public EmailAlreadyUsedException(Throwable cause) {
        super("Šis el. paštas jau naudojamas.", cause);
    }
}
