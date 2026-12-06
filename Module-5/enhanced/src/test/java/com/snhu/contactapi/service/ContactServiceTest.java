package com.snhu.contactapi.service;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.snhu.contactapi.model.Contact;

public class ContactServiceTest {
    private ContactService service;
    private Contact defaultContact;

    @BeforeEach
    public void setUp() {
        service = new ContactService();
        // baseline default contact ready to use across multiple test methods
        defaultContact = new Contact("1", "Jane", "Smith", "9876543210", "456 Oak Ave");
    }

    @Test
    public void testAddContactSuccess() {
        assertTrue(service.addContact(defaultContact));
        assertEquals(defaultContact, service.getContact("1"));
    }

    @Test
    public void testAddDuplicateContactIdFails() {
        Contact contact2 = new Contact("1", "Bob", "Jones", "5556667777", "789 Pine St");
        assertTrue(service.addContact(defaultContact));
        assertFalse(service.addContact(contact2));
    }

    @Test
    public void testDeleteContactSuccess() {
        service.addContact(defaultContact);
        assertTrue(service.deleteContact("1"));
        assertNull(service.getContact("1")); // Confirms it's actually gone
    }

    @Test
    public void testDeleteNonExistentContactFails() {
        assertFalse(service.deleteContact("999"));
    }

    @Test
    public void testUpdateContactSuccess() {
        service.addContact(defaultContact);

        // Update all fields
        assertTrue(service.updateContactFields("1", "Alice", "Brown", "1112223333", "789 Elm Rd"));

        Contact updated = service.getContact("1");
        assertEquals("Alice", updated.getFirstName());
        assertEquals("Brown", updated.getLastName());
        assertEquals("1112223333", updated.getPhone());
        assertEquals("789 Elm Rd", updated.getAddress());
    }

    @Test
    public void testUpdateContactPartialFields() {
        service.addContact(defaultContact);

        assertTrue(service.updateContactFields("1", null, "NewLast", null, "New Address St"));

        Contact updated = service.getContact("1");
        assertEquals("Jane", updated.getFirstName());          // Remained unchanged
        assertEquals("NewLast", updated.getLastName());        // Updated
        assertEquals("9876543210", updated.getPhone());       // Remained unchanged
        assertEquals("New Address St", updated.getAddress());  // Updated
    }

    @Test
    public void testInvalidUpdateLeavesContactUnchanged() {
        service.addContact(defaultContact);

        // Valid first name but invalid phone: the whole update is rejected.
        assertThrows(IllegalArgumentException.class,
                () -> service.updateContactFields("1", "Alice", null, "abc", null));

        Contact unchanged = service.getContact("1");
        assertEquals("Jane", unchanged.getFirstName());
        assertEquals("9876543210", unchanged.getPhone());
    }

    @Test
    public void testUpdateNonExistentContactFails() {
        assertFalse(service.updateContactFields("999", "Alice", "Brown", "1112223333", "789 Elm Rd"));
    }
}