package com.snhu.contactapi.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Centralized translation of exceptions into HTTP error responses, using the
 * standard RFC 9457 "problem details" JSON format.
 *
 * Extending ResponseEntityExceptionHandler keeps Spring's correct status codes
 * for framework errors (e.g. malformed JSON -> 400, wrong HTTP method -> 405),
 * so the catch-all handler below only sees truly unexpected exceptions.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Contact's validation rules throw IllegalArgumentException: client error, not server error. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleValidationError(IllegalArgumentException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(DuplicateContactException.class)
    public ProblemDetail handleDuplicate(DuplicateContactException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(DuplicateTaskException.class)
    public ProblemDetail handleDuplicateTask(DuplicateTaskException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * Last-resort handler. The full exception is logged on the server, but the
     * client only gets a generic message, so internal details (class names,
     * stack traces, data) are never leaked in the response.
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.");
    }
}
