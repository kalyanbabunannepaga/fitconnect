package com.fitconnect.profile;

import org.springframework.http.HttpStatus;

/** A refusal with a message that is safe to show to the user. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    /** The HTTP status to answer with. */
    public HttpStatus status() {
        return status;
    }
}
