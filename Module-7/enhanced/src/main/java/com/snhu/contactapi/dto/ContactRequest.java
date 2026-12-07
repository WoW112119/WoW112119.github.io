package com.snhu.contactapi.dto;

/**
 * JSON body for POST /api/contacts. Field validation is not duplicated here;
 * it is enforced by the Contact model when the contact is constructed.
 */
public record ContactRequest(
        String contactId,
        String firstName,
        String lastName,
        String phone,
        String address) {
}
