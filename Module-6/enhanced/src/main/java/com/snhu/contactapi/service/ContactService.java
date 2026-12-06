package com.snhu.contactapi.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.snhu.contactapi.model.Contact;

/**
 * In-memory contact store. Spring creates a single shared instance of this
 * service, so the map must be safe for concurrent requests.
 */
@Service
public class ContactService {
    private final Map<String, Contact> contacts = new ConcurrentHashMap<>();

    public boolean addContact(Contact contact) {
        if (contact == null) {
            return false;
        }
        // putIfAbsent checks and inserts in one atomic step, so two concurrent
        // requests can't both add the same ID.
        return contacts.putIfAbsent(contact.getContactId(), contact) == null;
    }

    public boolean deleteContact(String contactId) {
        if (contactId == null) {
            return false;
        }
        return contacts.remove(contactId) != null;
    }

    /**
     * Updates the given fields of an existing contact; null fields are left
     * unchanged. The update is all-or-nothing: a new Contact is built from the
     * merged values (running every validation rule in Contact), and it only
     * replaces the stored contact if construction succeeds. If any field is
     * invalid, IllegalArgumentException is thrown and the stored contact is
     * untouched.
     *
     * @return true if the contact was updated, false if no contact has that ID
     */
    public boolean updateContactFields(String contactId, String firstName, String lastName, String phone, String address) {
        if (contactId == null) {
            return false;
        }
        Contact updated = contacts.computeIfPresent(contactId, (id, current) -> new Contact(
                id,
                firstName != null ? firstName : current.getFirstName(),
                lastName != null ? lastName : current.getLastName(),
                phone != null ? phone : current.getPhone(),
                address != null ? address : current.getAddress()));
        return updated != null;
    }

    public Contact getContact(String contactId) {
        if (contactId == null) {
            return null;
        }
        return contacts.get(contactId);
    }
}
