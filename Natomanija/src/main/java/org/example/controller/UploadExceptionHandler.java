package org.example.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.HttpMediaTypeNotSupportedException;

@RestControllerAdvice
public class UploadExceptionHandler {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.CONTENT_TOO_LARGE)
    public ApiError scoreTooLarge() {
        return new ApiError("SCORE_TOO_LARGE", "PDF negali viršyti 10 MiB.");
    }

    @ExceptionHandler(MultipartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError invalidUpload() {
        return new ApiError("INVALID_REQUEST", "Nepavyko perskaityti failo užklausos. Pasirinkite PDF ir bandykite dar kartą.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    @ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
    public ApiError unsupportedContentType() {
        return new ApiError("UNSUPPORTED_MEDIA_TYPE", "Užklausos turinio tipas nepalaikomas.");
    }
}
