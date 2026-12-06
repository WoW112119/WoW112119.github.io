package com.snhu.contactapi.exception;

/** Thrown when a client tries to create a task whose ID already exists. */
public class DuplicateTaskException extends RuntimeException {

    public DuplicateTaskException(String taskId) {
        super("A task with ID '" + taskId + "' already exists");
    }
}
