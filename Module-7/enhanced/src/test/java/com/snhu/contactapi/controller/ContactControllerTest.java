package com.snhu.contactapi.controller;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.transaction.support.TransactionOperations;

import com.snhu.contactapi.exception.GlobalExceptionHandler;
import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.service.ContactService;
import com.snhu.contactapi.store.InMemoryContactStore;
import com.snhu.contactapi.store.InMemoryTaskStore;

/**
 * Tests the HTTP layer: request mapping, JSON handling, and status codes.
 * A fresh ContactService is created for every test so no data leaks between tests.
 */
public class ContactControllerTest {

    private static final String VALID_CONTACT = """
            {"contactId":"1","firstName":"Jane","lastName":"Smith",
             "phone":"9876543210","address":"456 Oak Ave"}
            """;

    private MockMvc mockMvc;
    private InMemoryTaskStore taskStore;

    @BeforeEach
    public void setUp() {
        taskStore = new InMemoryTaskStore();
        ContactService service = new ContactService(new InMemoryContactStore(), taskStore,
                TransactionOperations.withoutTransaction());
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ContactController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private void createDefaultContact() throws Exception {
        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_CONTACT))
                .andExpect(status().isCreated());
    }

    // ---------- POST ----------

    @Test
    public void testCreateContactReturns201WithLocation() throws Exception {
        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_CONTACT))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/contacts/1")))
                .andExpect(jsonPath("$.contactId").value("1"))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.lastName").value("Smith"))
                .andExpect(jsonPath("$.phone").value("9876543210"))
                .andExpect(jsonPath("$.address").value("456 Oak Ave"));
    }

    @Test
    public void testCreateDuplicateContactReturns409() throws Exception {
        createDefaultContact();

        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_CONTACT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A contact with ID '1' already exists"));
    }

    @Test
    public void testCreateContactWithInvalidPhoneReturns400() throws Exception {
        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contactId":"2","firstName":"Jane","lastName":"Smith",
                                 "phone":"12345","address":"456 Oak Ave"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid phone number. Must be exactly 10 digits."));
    }

    @Test
    public void testCreateContactWithMissingFieldReturns400() throws Exception {
        // lastName omitted -> null -> rejected by Contact validation
        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contactId":"2","firstName":"Jane",
                                 "phone":"9876543210","address":"456 Oak Ave"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid last name"));
    }

    @Test
    public void testCreateContactWithMalformedJsonReturns400() throws Exception {
        mockMvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not valid json"))
                .andExpect(status().isBadRequest());
    }

    // ---------- GET ----------

    @Test
    public void testGetExistingContactReturns200() throws Exception {
        createDefaultContact();

        mockMvc.perform(get("/api/contacts/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contactId").value("1"))
                .andExpect(jsonPath("$.firstName").value("Jane"));
    }

    @Test
    public void testGetMissingContactReturns404() throws Exception {
        mockMvc.perform(get("/api/contacts/999"))
                .andExpect(status().isNotFound());
    }

    // ---------- PUT ----------

    @Test
    public void testUpdateContactReturns200WithUpdatedFields() throws Exception {
        createDefaultContact();

        mockMvc.perform(put("/api/contacts/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"lastName":"Brown","phone":"1112223333"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Jane"))       // unchanged
                .andExpect(jsonPath("$.lastName").value("Brown"))       // updated
                .andExpect(jsonPath("$.phone").value("1112223333"))     // updated
                .andExpect(jsonPath("$.address").value("456 Oak Ave")); // unchanged
    }

    @Test
    public void testUpdateMissingContactReturns404() throws Exception {
        mockMvc.perform(put("/api/contacts/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Alice"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    public void testInvalidUpdateReturns400AndLeavesContactUnchanged() throws Exception {
        createDefaultContact();

        // Valid first name + invalid phone: the whole update must be rejected.
        mockMvc.perform(put("/api/contacts/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Alice","phone":"abc"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/contacts/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.phone").value("9876543210"));
    }

    // ---------- DELETE ----------

    @Test
    public void testDeleteContactReturns204ThenGetReturns404() throws Exception {
        createDefaultContact();

        mockMvc.perform(delete("/api/contacts/1"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/contacts/1"))
                .andExpect(status().isNotFound());
    }

    @Test
    public void testDeleteMissingContactReturns404() throws Exception {
        mockMvc.perform(delete("/api/contacts/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    public void testDeleteContactWithTasksReturns409AndKeepsContact() throws Exception {
        createDefaultContact();
        LocalDateTime created = LocalDateTime.of(2026, 11, 21, 12, 0);
        taskStore.insert(new Task("T1", "1", "Task", "Description", 3, created.plusDays(7), created));

        mockMvc.perform(delete("/api/contacts/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Contact '1' still has 1 task; delete or claim them before deleting the contact"));

        mockMvc.perform(get("/api/contacts/1"))
                .andExpect(status().isOk());
    }
}
