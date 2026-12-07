package com.snhu.contactapi.service;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.transaction.support.TransactionOperations;

import java.time.LocalDateTime;

import com.snhu.contactapi.exception.ContactHasTasksException;
import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.store.InMemoryContactStore;
import com.snhu.contactapi.store.InMemoryTaskStore;

public class ContactServiceTest {
    private ContactService service;
    private InMemoryTaskStore taskStore;
    private Contact defaultContact;

    @BeforeEach
    public void setUp() {
        // In-memory stores: these tests check business rules, not the database.
        taskStore = new InMemoryTaskStore();
        service = new ContactService(new InMemoryContactStore(), taskStore,
                TransactionOperations.withoutTransaction());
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

    // ---------- Referential integrity (ON DELETE RESTRICT) ----------

    private static Task taskFor(String taskId, String contactId) {
        LocalDateTime created = LocalDateTime.of(2026, 11, 21, 12, 0);
        return new Task(taskId, contactId, "Task", "Description", 3, created.plusDays(7), created);
    }

    @Test
    public void testDeleteContactWithTasksIsRejected() {
        service.addContact(defaultContact);
        taskStore.insert(taskFor("T1", "1"));
        taskStore.insert(taskFor("T2", "1"));

        ContactHasTasksException ex = assertThrows(ContactHasTasksException.class,
                () -> service.deleteContact("1"));
        assertEquals("Contact '1' still has 2 tasks; delete or claim them before deleting the contact",
                ex.getMessage());
        assertNotNull(service.getContact("1"), "Contact must not be deleted");
    }

    @Test
    public void testDeleteContactSucceedsOnceItsTasksAreGone() {
        service.addContact(defaultContact);
        taskStore.insert(taskFor("T1", "1"));
        taskStore.insert(taskFor("OTHER", null));   // unlinked tasks don't block the delete

        assertThrows(ContactHasTasksException.class, () -> service.deleteContact("1"));
        taskStore.deleteById("T1");
        assertTrue(service.deleteContact("1"));
        assertNull(service.getContact("1"));
    }
}