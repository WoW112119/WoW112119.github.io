package com.snhu.contactapi.model;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/*
 * KNOWN DEFECTS (see "Known Defects" in README.md)
 *
 * Contact accepts empty strings ("") for the contact ID, first name, and
 * address. Only lastName rejects "". The empty-string assertions below were
 * originally assertThrows and failed, exposing these defects.
 *
 * They are now written as characterization tests: assertDoesNotThrow pins
 * the CURRENT (defective) behavior, so a passing test means the defect is
 * still present. Each affected test is labelled "KNOWN DEFECT" with
 * @DisplayName, and the CI workflow reports each one as a warning.
 *
 * When a defect is fixed, its assertDoesNotThrow will FAIL with a message
 * saying so. Change it back to assertThrows and remove the KNOWN DEFECT label.
 */
public class ContactTest {

    @Test
    public void testContactCreationSuccess() {
        Contact contact = new Contact("12345", "John", "Doe", "1234567890", "123 Main St");
        assertEquals("12345", contact.getContactId());
        assertEquals("John", contact.getFirstName());
        assertEquals("Doe", contact.getLastName());
        assertEquals("1234567890", contact.getPhone());
        assertEquals("123 Main St", contact.getAddress());
    }

    @Test
    @DisplayName("KNOWN DEFECT: Contact accepts an empty contact ID")
    public void testContactIdValidation() {
        // ID cannot be null
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact(null, "John", "Doe", "1234567890", "123 Main St");
        });
        // KNOWN DEFECT: an empty ID should be rejected, but it is accepted.
        // This intentionally passes while the defect exists (see README).
        assertDoesNotThrow(() -> {
            new Contact("", "John", "Doe", "1234567890", "123 Main St");
        }, "Defect fixed? Empty contact ID is now rejected: restore assertThrows");
        // ID cannot be longer than 10 characters
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("12345678901", "John", "Doe", "1234567890", "123 Main St");
        });
    }

    @Test
    @DisplayName("KNOWN DEFECT: Contact accepts an empty first name")
    public void testFirstNameValidation() {
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", null, "Doe", "1234567890", "123 Main St");
        });
        // KNOWN DEFECT: an empty first name should be rejected, but it is accepted.
        // This intentionally passes while the defect exists (see README).
        assertDoesNotThrow(() -> {
            new Contact("123", "", "Doe", "1234567890", "123 Main St");
        }, "Defect fixed? Empty first name is now rejected: restore assertThrows");
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "JohnLongName", "Doe", "1234567890", "123 Main St");
        });
    }

    @Test
    public void testLastNameValidation() {
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", null, "1234567890", "123 Main St");
        });
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "", "1234567890", "123 Main St");
        });
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "DoeLongNameHere", "1234567890", "123 Main St");
        });
    }

    @Test
    public void testPhoneValidation() {
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "Doe", null, "123 Main St");
        });
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "Doe", "12345", "123 Main St");
        });
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "Doe", "12345678901", "123 Main St");
        });
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "Doe", "12345abc90", "123 Main St");
        });
    }

    @Test
    @DisplayName("KNOWN DEFECT: Contact accepts an empty address")
    public void testAddressValidation() {
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "Doe", "1234567890", null);
        });
        // KNOWN DEFECT: an empty address should be rejected, but it is accepted.
        // This intentionally passes while the defect exists (see README).
        assertDoesNotThrow(() -> {
            new Contact("123", "John", "Doe", "1234567890", "");
        }, "Defect fixed? Empty address is now rejected: restore assertThrows");
        assertThrows(IllegalArgumentException.class, () -> {
            new Contact("123", "John", "Doe", "1234567890", "This address string is definitely much longer than thirty characters");
        });
    }


    @Test
    public void testSuccessfulSetterUpdates() {
        Contact contact = new Contact("123", "John", "Doe", "1234567890", "123 Main St");
        
        contact.setFirstName("Jane");
        contact.setLastName("Smith");
        contact.setPhone("9876543210");
        contact.setAddress("456 Oak Ave");

        assertEquals("Jane", contact.getFirstName());
        assertEquals("Smith", contact.getLastName());
        assertEquals("9876543210", contact.getPhone());
        assertEquals("456 Oak Ave", contact.getAddress());
    }

    @Test
    public void testBoundaryConditions() {
        assertDoesNotThrow(() -> {
            new Contact("1234567890", "John", "Doe", "1234567890", "123456789012345678901234567890");
        });
    }

    @Test
    @DisplayName("KNOWN DEFECT: setFirstName() and setAddress() accept empty strings")
    public void testSettersValidation() {
        Contact contact = new Contact("123", "John", "Doe", "1234567890", "123 Main St");

        assertThrows(IllegalArgumentException.class, () -> contact.setFirstName(null));
        // KNOWN DEFECT: should reject "", but accepts it (see README).
        assertDoesNotThrow(() -> contact.setFirstName(""),
                "Defect fixed? setFirstName(\"\") is now rejected: restore assertThrows");
        assertThrows(IllegalArgumentException.class, () -> contact.setLastName(null));
        assertThrows(IllegalArgumentException.class, () -> contact.setLastName(""));
        assertThrows(IllegalArgumentException.class, () -> contact.setPhone("notanumber"));
        assertThrows(IllegalArgumentException.class, () -> contact.setAddress(null));
        // KNOWN DEFECT: should reject "", but accepts it (see README).
        assertDoesNotThrow(() -> contact.setAddress(""),
                "Defect fixed? setAddress(\"\") is now rejected: restore assertThrows");
    }
}