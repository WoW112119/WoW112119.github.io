package com.snhu.contactapi.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionOperations;

import com.snhu.contactapi.controller.ContactController;
import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.service.ContactService;
import com.snhu.contactapi.store.InMemoryContactStore;
import com.snhu.contactapi.store.InMemoryTaskStore;

/**
 * Tests the catch-all and framework error handling in GlobalExceptionHandler.
 * (The 400 and 409 handlers are covered in ContactControllerTest.)
 */
public class GlobalExceptionHandlerTest {

    private static final String SECRET = "internal-secret-detail";

    private MockMvc mockMvc;

    @BeforeEach
    public void setUp() {
        // A service that fails unexpectedly, simulating a server-side bug.
        ContactService failingService = new ContactService(new InMemoryContactStore(),
                new InMemoryTaskStore(), TransactionOperations.withoutTransaction()) {
            @Override
            public Contact getContact(String contactId) {
                throw new IllegalStateException(SECRET);
            }
        };

        mockMvc = MockMvcBuilders
                .standaloneSetup(new ContactController(failingService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    public void testUnexpectedErrorReturns500WithoutLeakingDetails() throws Exception {
        mockMvc.perform(get("/api/contacts/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(content().string(not(containsString(SECRET))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    @Test
    public void testDatabaseConstraintViolationReturns409WithoutLeakingDetails() throws Exception {
        // What PostgreSQL reports when a foreign key is violated. It names the
        // table, the constraint and the submitted value: none of it may reach the client.
        String dbMessage = "ERROR: update or delete on table \"contacts\" violates foreign key "
                + "constraint \"fk_tasks_contact\" on table \"tasks\" Detail: Key (contact_id)=(1) "
                + "is still referenced from table \"tasks\".";
        ContactService racingService = new ContactService(new InMemoryContactStore(),
                new InMemoryTaskStore(), TransactionOperations.withoutTransaction()) {
            @Override
            public boolean deleteContact(String contactId) {
                throw new DataIntegrityViolationException("could not execute statement",
                        new SQLException(dbMessage, "23503"));
            }
        };
        MockMvc racingMvc = MockMvcBuilders
                .standaloneSetup(new ContactController(racingService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        racingMvc.perform(delete("/api/contacts/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "The request conflicts with the current state of the stored data."))
                .andExpect(content().string(not(containsString("fk_tasks_contact"))))
                .andExpect(content().string(not(containsString("contact_id"))))
                .andExpect(content().string(not(containsString("violates"))))
                .andExpect(content().string(not(containsString("could not execute statement"))));
    }

    @Test
    public void testUnsupportedMethodStillReturns405() throws Exception {
        // Framework errors must keep their proper status, not fall into the 500 catch-all.
        mockMvc.perform(patch("/api/contacts/1"))
                .andExpect(status().isMethodNotAllowed());
    }
}
