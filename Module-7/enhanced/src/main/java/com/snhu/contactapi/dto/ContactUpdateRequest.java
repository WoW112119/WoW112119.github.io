package com.snhu.contactapi.dto;

/**
 * JSON body for PUT /api/contacts/{id}. The ID comes from the URL path, so it
 * is not part of the body. Any field left out (null) keeps its current value.
 */
public record ContactUpdateRequest(
        String firstName,
        String lastName,
        String phone,
        String address) {
}
