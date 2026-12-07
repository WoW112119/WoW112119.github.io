package com.snhu.contactapi.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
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

    /** DELETE of a contact that still has tasks (the service's ON DELETE RESTRICT pre-check). */
    @ExceptionHandler(ContactHasTasksException.class)
    public ProblemDetail handleContactHasTasks(ContactHasTasksException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * The database rejected a write: a primary key, foreign key, or CHECK
     * constraint was violated. The services check these rules first, so this
     * normally only happens when two requests race (e.g. two inserts of the
     * same ID, or a task linked to a contact while it is being deleted).
     *
     * The client gets 409 with a fixed message. The database's own message is
     * logged on the server only: it names tables, columns and constraints, and
     * can include the submitted values, none of which should reach the client.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.warn("Database constraint violation: {}", ex.getMostSpecificCause().getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The request conflicts with the current state of the stored data.");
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
