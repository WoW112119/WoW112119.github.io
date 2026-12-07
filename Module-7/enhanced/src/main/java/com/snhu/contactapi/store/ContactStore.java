package com.snhu.contactapi.store;

import java.util.Optional;
import java.util.function.UnaryOperator;

import com.snhu.contactapi.model.Contact;

/**
 * Where contacts are kept. ContactService depends on this interface, not on a
 * database, so the business rules can be unit-tested against a simple
 * in-memory implementation while the application uses PostgreSQL
 * (JpaContactStore).
 *
 * Implementations are called inside a transaction opened by the service, so
 * a service method that calls several store methods sees and changes the data
 * as one unit.
 */
public interface ContactStore {

    /** @return true if inserted; false if a contact with that ID already exists */
    boolean insert(Contact contact);

    Optional<Contact> findById(String contactId);

    boolean existsById(String contactId);

    /**
     * Replaces the stored contact with change.apply(current), atomically: no
     * other update to the same contact can happen in between. If change throws,
     * the stored contact is left untouched.
     *
     * @return true if updated; false if no contact has that ID
     */
    boolean update(String contactId, UnaryOperator<Contact> change);

    /** @return true if a contact was deleted; false if no contact had that ID */
    boolean deleteById(String contactId);
}
