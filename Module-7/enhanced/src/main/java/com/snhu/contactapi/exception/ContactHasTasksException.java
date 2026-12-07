package com.snhu.contactapi.exception;

/**
 * Thrown when a client tries to delete a contact that still has tasks linked
 * to it. The tasks table's foreign key is ON DELETE RESTRICT, so the database
 * would refuse the delete anyway; checking first gives the client a clear
 * 409 Conflict message instead of a generic one.
 */
public class ContactHasTasksException extends RuntimeException {

    public ContactHasTasksException(String contactId, long taskCount) {
        super("Contact '" + contactId + "' still has " + taskCount
                + (taskCount == 1 ? " task" : " tasks")
                + "; delete or claim them before deleting the contact");
    }
}
