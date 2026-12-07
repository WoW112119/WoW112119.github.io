package com.snhu.contactapi.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.snhu.contactapi.dto.ContactRequest;
import com.snhu.contactapi.dto.ContactUpdateRequest;
import com.snhu.contactapi.exception.DuplicateContactException;
import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.service.ContactService;

/**
 * REST endpoints for managing contacts.
 *
 * Error responses (see GlobalExceptionHandler):
 *   400 Bad Request - a field fails Contact's validation rules
 *   404 Not Found   - no contact with the given ID
 *   409 Conflict    - POST with an ID that already exists, or DELETE of a
 *                     contact that still has tasks linked to it
 */
@RestController
@RequestMapping("/api/contacts")
public class ContactController {

    private final ContactService contactService;

    public ContactController(ContactService contactService) {
        this.contactService = contactService;
    }

    /** Creates a contact. Returns 201 with a Location header pointing to the new contact. */
    @PostMapping
    public ResponseEntity<Contact> addContact(@RequestBody ContactRequest request) {
        // Constructing the Contact runs all validation rules (400 on failure).
        Contact contact = new Contact(
                request.contactId(),
                request.firstName(),
                request.lastName(),
                request.phone(),
                request.address());

        if (!contactService.addContact(contact)) {
            throw new DuplicateContactException(contact.getContactId());
        }

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(contact.getContactId())
                .toUri();
        return ResponseEntity.created(location).body(contact);
    }

    /** Returns the contact, or 404 if it doesn't exist. */
    @GetMapping("/{id}")
    public ResponseEntity<Contact> getContact(@PathVariable String id) {
        Contact contact = contactService.getContact(id);
        return contact != null ? ResponseEntity.ok(contact) : ResponseEntity.notFound().build();
    }

    /**
     * Updates the contact. Fields omitted from the body are left unchanged
     * (partial update). Returns 200 with the updated contact, or 404.
     */
    @PutMapping("/{id}")
    public ResponseEntity<Contact> updateContact(@PathVariable String id,
                                                 @RequestBody ContactUpdateRequest request) {
        boolean updated = contactService.updateContactFields(
                id,
                request.firstName(),
                request.lastName(),
                request.phone(),
                request.address());

        if (!updated) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(contactService.getContact(id));
    }

    /**
     * Deletes the contact. Returns 204, 404 if it doesn't exist, or 409 if
     * tasks are still linked to it (ContactHasTasksException).
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteContact(@PathVariable String id) {
        return contactService.deleteContact(id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
