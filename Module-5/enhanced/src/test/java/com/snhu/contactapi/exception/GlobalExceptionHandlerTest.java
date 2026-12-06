package com.snhu.contactapi.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.snhu.contactapi.controller.ContactController;
import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.service.ContactService;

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
        ContactService failingService = new ContactService() {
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
    public void testUnsupportedMethodStillReturns405() throws Exception {
        // Framework errors must keep their proper status, not fall into the 500 catch-all.
        mockMvc.perform(patch("/api/contacts/1"))
                .andExpect(status().isMethodNotAllowed());
    }
}
