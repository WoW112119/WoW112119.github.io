package com.snhu.contactapi.store.jpa;

import com.snhu.contactapi.model.Contact;

/** Converts between the Contact domain class and its database row. */
final class ContactMapper {

    private ContactMapper() {
    }

    static ContactEntity toEntity(Contact contact) {
        return new ContactEntity(
                contact.getContactId(),
                contact.getFirstName(),
                contact.getLastName(),
                contact.getPhone(),
                contact.getAddress());
    }

    /** Runs Contact's validation rules again, so a row that breaks them is never returned. */
    static Contact toDomain(ContactEntity entity) {
        return new Contact(
                entity.getContactId(),
                entity.getFirstName(),
                entity.getLastName(),
                entity.getPhone(),
                entity.getAddress());
    }

    /** Copies the editable fields of contact onto an entity loaded from the database. */
    static void copyInto(Contact contact, ContactEntity entity) {
        entity.setFields(
                contact.getFirstName(),
                contact.getLastName(),
                contact.getPhone(),
                contact.getAddress());
    }
}
