package com.snhu.contactapi.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.snhu.contactapi.exception.ContactHasTasksException;
import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.store.ContactStore;
import com.snhu.contactapi.store.TaskStore;

/**
 * Contact business rules, on top of a ContactStore (PostgreSQL in the
 * application, an in-memory map in unit tests).
 *
 * Every state-changing method runs in one transaction (via TransactionOperations,
 * which is Spring's TransactionTemplate in the application). If any step fails,
 * every change in that call is rolled back.
 */
@Service
public class ContactService {

    private final ContactStore contacts;
    private final TaskStore tasks;
    private final TransactionOperations tx;

    public ContactService(ContactStore contacts, TaskStore tasks, TransactionOperations tx) {
        this.contacts = contacts;
        this.tasks = tasks;
        this.tx = tx;
    }

    /** @return true if added; false if the contact is null or its ID already exists */
    public boolean addContact(Contact contact) {
        if (contact == null) {
            return false;
        }
        return Boolean.TRUE.equals(tx.execute(status -> contacts.insert(contact)));
    }

    /**
     * Deletes the contact, unless tasks are still linked to it.
     *
     * The check and the delete run in one transaction. If a task is linked by
     * a concurrent request between the two, the database's ON DELETE RESTRICT
     * foreign key rejects the delete, the transaction rolls back, and the
     * client gets 409 from GlobalExceptionHandler.
     *
     * @return true if deleted; false if no contact has that ID
     * @throws ContactHasTasksException if tasks are linked to the contact
     */
    public boolean deleteContact(String contactId) {
        if (contactId == null) {
            return false;
        }
        return Boolean.TRUE.equals(tx.execute(status -> {
            long linkedTasks = tasks.countByContactId(contactId);
            if (linkedTasks > 0) {
                throw new ContactHasTasksException(contactId, linkedTasks);
            }
            return contacts.deleteById(contactId);
        }));
    }

    /**
     * Updates the given fields of an existing contact; null fields are left
     * unchanged. The update is all-or-nothing: a new Contact is built from the
     * merged values (running every validation rule in Contact), and it only
     * replaces the stored contact if construction succeeds. If any field is
     * invalid, IllegalArgumentException is thrown, the transaction rolls back,
     * and the stored contact is untouched.
     *
     * @return true if the contact was updated, false if no contact has that ID
     */
    public boolean updateContactFields(String contactId, String firstName, String lastName, String phone, String address) {
        if (contactId == null) {
            return false;
        }
        return Boolean.TRUE.equals(tx.execute(status -> contacts.update(contactId, current -> new Contact(
                contactId,
                firstName != null ? firstName : current.getFirstName(),
                lastName != null ? lastName : current.getLastName(),
                phone != null ? phone : current.getPhone(),
                address != null ? address : current.getAddress()))));
    }

    /** @return the contact, or null if there is no contact with that ID */
    public Contact getContact(String contactId) {
        if (contactId == null) {
            return null;
        }
        return contacts.findById(contactId).orElse(null);
    }
}
