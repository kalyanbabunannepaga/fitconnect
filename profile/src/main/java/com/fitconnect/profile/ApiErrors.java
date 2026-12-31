package com.fitconnect.profile;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns an {@link ApiException} into a standard problem reply. Other errors never show their details. */
@RestControllerAdvice
public class ApiErrors {

    /** Copies the status and the message meant for the user. */
    @ExceptionHandler(ApiException.class)
    public ProblemDetail handle(ApiException e) {
        return ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
    }
}
