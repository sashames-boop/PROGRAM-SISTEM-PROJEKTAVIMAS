package org.example.controller;

import jakarta.validation.ConstraintViolationException;
import org.example.auth.EmailAlreadyUsedException;
import org.example.auth.InvalidCredentialsException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthExceptionHandler {

    @ExceptionHandler(InvalidCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ApiError invalidCredentials(InvalidCredentialsException exception) {
        return new ApiError("INVALID_CREDENTIALS", exception.getMessage());
    }

    @ExceptionHandler(EmailAlreadyUsedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError emailAlreadyUsed(EmailAlreadyUsedException exception) {
        return new ApiError("EMAIL_ALREADY_USED", exception.getMessage());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError invalidUser() {
        return new ApiError("VALIDATION_ERROR", "Patikrinkite vardą ir el. paštą.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError invalidInput(IllegalArgumentException exception) {
        return new ApiError("VALIDATION_ERROR", exception.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError invalidJson() {
        return new ApiError("INVALID_REQUEST", "Nepavyko perskaityti JSON. Patikrinkite užklausos laukus ir jų tipus.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    public ApiError unsupportedContentType() {
        return new ApiError("UNSUPPORTED_MEDIA_TYPE", "Siųskite JSON su Content-Type: application/json.");
    }
}
