package com.snhu.contactapi.store;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

import com.snhu.contactapi.model.Contact;

/**
 * Test-only ContactStore backed by a ConcurrentHashMap (the storage the
 * service used before PostgreSQL). Unit tests use it to check business rules
 * quickly and without a database; the integration tests check the same rules
 * against the real PostgreSQL store.
 */
public class InMemoryContactStore implements ContactStore {

    private final Map<String, Contact> contacts = new ConcurrentHashMap<>();

    @Override
    public boolean insert(Contact contact) {
        // putIfAbsent checks and inserts in one atomic step.
        return contacts.putIfAbsent(contact.getContactId(), contact) == null;
    }

    @Override
    public Optional<Contact> findById(String contactId) {
        return Optional.ofNullable(contacts.get(contactId));
    }

    @Override
    public boolean existsById(String contactId) {
        return contacts.containsKey(contactId);
    }

    /** computeIfPresent is atomic per key; if change throws, the mapping is left as it was. */
    @Override
    public boolean update(String contactId, UnaryOperator<Contact> change) {
        return contacts.computeIfPresent(contactId, (id, current) -> change.apply(current)) != null;
    }

    @Override
    public boolean deleteById(String contactId) {
        return contacts.remove(contactId) != null;
    }
}
