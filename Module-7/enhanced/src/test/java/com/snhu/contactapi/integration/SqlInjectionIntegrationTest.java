package com.snhu.contactapi.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.service.ContactService;
import com.snhu.contactapi.service.TaskService;

/**
 * SQL injection payloads sent through the API are stored and compared as
 * plain data, because every query uses bound parameters. The payloads fit the
 * 10-character ID limit, so they get past the model's validation and really
 * reach the database.
 */
@SpringBootTest
@Import(PostgresTestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
public class SqlInjectionIntegrationTest {

    private static final String DROP_PAYLOAD = "'; DROP--";       // 9 characters
    private static final String OR_PAYLOAD = "x' OR 1=1";         // 9 characters

    @Autowired private WebApplicationContext context;
    @Autowired private ContactService contactService;
    @Autowired private TaskService taskService;
    @Autowired private DataSource dataSource;

    private MockMvc mockMvc;
    private JdbcClient jdbc;

    @BeforeEach
    public void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        jdbc = JdbcClient.create(dataSource);
        jdbc.sql("DELETE FROM tasks").update();
        jdbc.sql("DELETE FROM contacts").update();
        taskService.reloadFromStore();
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private void assertTablesStillExist() {
        String contacts = jdbc.sql("SELECT to_regclass('public.contacts')::text").query(String.class).single();
        String tasks = jdbc.sql("SELECT to_regclass('public.tasks')::text").query(String.class).single();
        assertEquals("contacts", contacts);
        assertEquals("tasks", tasks);
    }

    @Test
    public void testInjectionPayloadsAreStoredAsPlainData() throws Exception {
        mockMvc.perform(post("/api/contacts").contentType(MediaType.APPLICATION_JSON).content("""
                        {"contactId":"%s","firstName":"Robert');","lastName":"%s",
                         "phone":"9876543210","address":"1 Main St; DROP TABLE tasks"}
                        """.formatted(DROP_PAYLOAD, OR_PAYLOAD)))
                .andExpect(status().isCreated());

        assertTablesStillExist();
        assertEquals(1, count("contacts"));

        Contact stored = contactService.getContact(DROP_PAYLOAD);
        assertNotNull(stored);
        assertEquals("Robert');", stored.getFirstName());
        assertEquals(OR_PAYLOAD, stored.getLastName());
        assertEquals("1 Main St; DROP TABLE tasks", stored.getAddress());
    }

    @Test
    public void testInjectionInPathMatchesNothing() throws Exception {
        mockMvc.perform(post("/api/contacts").contentType(MediaType.APPLICATION_JSON).content("""
                        {"contactId":"1","firstName":"Jane","lastName":"Smith",
                         "phone":"9876543210","address":"456 Oak Ave"}
                        """))
                .andExpect(status().isCreated());

        // If the ID were pasted into the SQL, "x' OR 1=1" would match every row.
        mockMvc.perform(get("/api/contacts/{id}", OR_PAYLOAD)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/contacts/{id}", "1' OR '1'='1")).andExpect(status().isNotFound());

        assertEquals(1, count("contacts"), "The real contact must not be deleted");
        mockMvc.perform(get("/api/contacts/1")).andExpect(status().isOk());
    }

    @Test
    public void testInjectionPayloadAsTaskIdIsQueuedAndClaimedAsData() throws Exception {
        mockMvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content("""
                        {"taskId":"%s","name":"DROP TABLE tasks","description":"'; DELETE FROM contacts; --",
                         "basePriority":1,"deadline":"2099-01-01T00:00:00"}
                        """.formatted(DROP_PAYLOAD)))
                .andExpect(status().isCreated());

        assertTablesStillExist();
        assertEquals(1, count("tasks"));

        mockMvc.perform(post("/api/tasks/queue/claim"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value(DROP_PAYLOAD))
                .andExpect(jsonPath("$.description").value("'; DELETE FROM contacts; --"));

        assertTablesStillExist();
        assertEquals(0, count("tasks"));
    }
}
