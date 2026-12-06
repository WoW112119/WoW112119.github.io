package com.snhu.contactapi.exception;

/** Thrown when a client tries to create a contact whose ID already exists. */
public class DuplicateContactException extends RuntimeException {

    public DuplicateContactException(String contactId) {
        super("A contact with ID '" + contactId + "' already exists");
    }
}
