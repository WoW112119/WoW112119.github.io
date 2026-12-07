package com.snhu.contactapi.store.jpa;

import java.util.Optional;
import java.util.function.UnaryOperator;

import org.springframework.stereotype.Repository;

import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.store.ContactStore;

/**
 * PostgreSQL-backed ContactStore. Each method is meant to run inside the
 * transaction that ContactService opens; the repository calls join it.
 */
@Repository
public class JpaContactStore implements ContactStore {

    private final ContactRepository repository;

    JpaContactStore(ContactRepository repository) {
        this.repository = repository;
    }

    /**
     * The existence check gives the normal "duplicate" answer. If two requests
     * insert the same ID at the same moment, both can pass the check; the
     * primary key then rejects the second INSERT, and GlobalExceptionHandler
     * turns that DataIntegrityViolationException into 409 Conflict as well.
     * saveAndFlush sends the INSERT now (not at commit) so that error surfaces
     * inside the service call.
     */
    @Override
    public boolean insert(Contact contact) {
        if (repository.existsById(contact.getContactId())) {
            return false;
        }
        repository.saveAndFlush(ContactMapper.toEntity(contact));
        return true;
    }

    @Override
    public Optional<Contact> findById(String contactId) {
        return repository.findById(contactId).map(ContactMapper::toDomain);
    }

    @Override
    public boolean existsById(String contactId) {
        return repository.existsById(contactId);
    }

    /**
     * Locks the row, builds the updated Contact (running its validation), and
     * copies the result onto the managed entity. JPA writes the UPDATE at
     * commit. If change throws, nothing was modified and the transaction
     * rolls back.
     */
    @Override
    public boolean update(String contactId, UnaryOperator<Contact> change) {
        Optional<ContactEntity> row = repository.findByIdForUpdate(contactId);
        if (row.isEmpty()) {
            return false;
        }
        Contact updated = change.apply(ContactMapper.toDomain(row.get()));
        ContactMapper.copyInto(updated, row.get());
        return true;
    }

    @Override
    public boolean deleteById(String contactId) {
        return repository.deleteByIdReturningCount(contactId) > 0;
    }
}
