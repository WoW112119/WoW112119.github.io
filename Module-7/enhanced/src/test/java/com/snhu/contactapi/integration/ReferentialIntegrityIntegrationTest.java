package com.snhu.contactapi.integration;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.snhu.contactapi.service.TaskService;

/**
 * Data integrity at both layers, against real PostgreSQL:
 *   - through the API: the services' checks give clear 400 / 409 answers;
 *   - directly in SQL: the schema's constraints reject the same bad data even
 *     when the Java checks are bypassed entirely (the backstop).
 */
@SpringBootTest
@Import(PostgresTestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
public class ReferentialIntegrityIntegrationTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 21, 12, 0);

    @Autowired private WebApplicationContext context;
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

    private ResultActions postContact(String id, String firstName) throws Exception {
        return mockMvc.perform(post("/api/contacts").contentType(MediaType.APPLICATION_JSON).content("""
                {"contactId":"%s","firstName":"%s","lastName":"Smith",
                 "phone":"9876543210","address":"456 Oak Ave"}
                """.formatted(id, firstName)));
    }

    private ResultActions postTask(String taskId, String contactId) throws Exception {
        return mockMvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content("""
                {"taskId":"%s","contactId":"%s","name":"Task","description":"Description",
                 "basePriority":3,"deadline":"2099-01-01T00:00:00"}
                """.formatted(taskId, contactId)));
    }

    private long count(String table) {
        // Table names can't be bound parameters; these come from the test code, never from input.
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private void insertContactRow(String id, String firstName, String lastName, String phone, String address) {
        jdbc.sql("INSERT INTO contacts (contact_id, first_name, last_name, phone, address) VALUES (?, ?, ?, ?, ?)")
                .params(id, firstName, lastName, phone, address)
                .update();
    }

    private void insertTaskRow(String id, String contactId, String name, int priority,
                               LocalDateTime deadline, LocalDateTime createdAt) {
        jdbc.sql("""
                INSERT INTO tasks (task_id, contact_id, name, description, base_priority, deadline, created_at)
                VALUES (?, ?, ?, 'Description', ?, ?, ?)
                """)
                .params(id, contactId, name, priority, deadline, createdAt)
                .update();
    }

    // ---------- Through the API ----------

    @Test
    public void testTaskForUnknownContactReturns400AndStoresNothing() throws Exception {
        postTask("T1", "NOPE")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid contact ID: no contact with that ID exists"));
        assertEquals(0, count("tasks"));
    }

    @Test
    @DisplayName("ON DELETE RESTRICT: deleting a contact with tasks returns 409 and keeps both rows")
    public void testDeleteContactWithTasksReturns409() throws Exception {
        postContact("C1", "Jane").andExpect(status().isCreated());
        postTask("T1", "C1").andExpect(status().isCreated());

        mockMvc.perform(delete("/api/contacts/C1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Contact 'C1' still has 1 task; delete or claim them before deleting the contact"))
                .andExpect(content().string(not(containsString("fk_tasks_contact"))));

        assertEquals(1, count("contacts"));
        assertEquals(1, count("tasks"));
    }

    @Test
    public void testDeleteContactSucceedsOnceItsTasksAreGone() throws Exception {
        postContact("C1", "Jane").andExpect(status().isCreated());
        postTask("T1", "C1").andExpect(status().isCreated());

        mockMvc.perform(delete("/api/tasks/T1")).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/contacts/C1")).andExpect(status().isNoContent());

        assertEquals(0, count("contacts"));
    }

    @Test
    @DisplayName("Duplicate POST returns 409 and does NOT overwrite the stored contact (Persistable)")
    public void testDuplicateContactIsRejectedNotOverwritten() throws Exception {
        postContact("1", "Jane").andExpect(status().isCreated());
        postContact("1", "Alice").andExpect(status().isConflict());

        mockMvc.perform(get("/api/contacts/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Jane"));
    }

    @Test
    public void testPartialUpdateIsPersisted() throws Exception {
        postContact("1", "Jane").andExpect(status().isCreated());

        mockMvc.perform(put("/api/contacts/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"1112223333\"}"))
                .andExpect(status().isOk());

        String phone = jdbc.sql("SELECT phone FROM contacts WHERE contact_id = ?").param("1")
                .query(String.class).single();
        String firstName = jdbc.sql("SELECT first_name FROM contacts WHERE contact_id = ?").param("1")
                .query(String.class).single();
        assertEquals("1112223333", phone);
        assertEquals("Jane", firstName);
    }

    @Test
    public void testInvalidUpdateIsRolledBack() throws Exception {
        postContact("1", "Jane").andExpect(status().isCreated());

        mockMvc.perform(put("/api/contacts/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Alice\",\"phone\":\"bad\"}"))
                .andExpect(status().isBadRequest());

        String firstName = jdbc.sql("SELECT first_name FROM contacts WHERE contact_id = ?").param("1")
                .query(String.class).single();
        assertEquals("Jane", firstName, "No field may change when any field is invalid");
    }

    // ---------- Directly in SQL: the database's own constraints ----------

    @Test
    public void testDatabaseRejectsTaskForUnknownContact() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertTaskRow("T1", "NOPE", "Task", 3, T0.plusDays(1), T0));
    }

    @Test
    public void testDatabaseRestrictsDeletingContactWithTasks() {
        insertContactRow("C1", "Jane", "Smith", "9876543210", "456 Oak Ave");
        insertTaskRow("T1", "C1", "Task", 3, T0.plusDays(1), T0);

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.sql("DELETE FROM contacts WHERE contact_id = ?").param("C1").update());
        assertEquals(1, count("contacts"));
    }

    @Test
    public void testDatabaseEnforcesTaskCheckConstraints() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertTaskRow("T1", null, "Task", 9, T0.plusDays(1), T0), "priority out of range");
        assertThrows(DataIntegrityViolationException.class,
                () -> insertTaskRow("T2", null, "Task", 3, T0, T0), "deadline not after createdAt");
        assertThrows(DataIntegrityViolationException.class,
                () -> insertTaskRow("T3", null, "   ", 3, T0.plusDays(1), T0), "blank name");
        assertThrows(DataIntegrityViolationException.class,
                () -> insertTaskRow("T4", null, "This name is far too long", 3, T0.plusDays(1), T0), "name > 20");
        assertEquals(0, count("tasks"));
    }

    @Test
    public void testDatabaseEnforcesContactCheckConstraints() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertContactRow("1", "Jane", "Smith", "12345abc90", "456 Oak Ave"), "non-digit phone");
        assertThrows(DataIntegrityViolationException.class,
                () -> insertContactRow("2", "Jane", "Smith", "12345", "456 Oak Ave"), "short phone");
        assertThrows(DataIntegrityViolationException.class,
                () -> insertContactRow("3", "Jane", "   ", "9876543210", "456 Oak Ave"), "blank last name");
        assertThrows(DataIntegrityViolationException.class,
                () -> insertContactRow("4", null, "Smith", "9876543210", "456 Oak Ave"), "null first name");
        assertEquals(0, count("contacts"));
    }

    @Test
    @DisplayName("KNOWN DEFECT (mirrored in the schema): empty contact ID, first name and address are stored")
    public void testSchemaMirrorsContactKnownDefects() throws Exception {
        // The schema deliberately matches Contact.java, defects included (see README).
        insertContactRow("", "", "Smith", "9876543210", "");
        assertEquals(1, count("contacts"));

        // And through the API: Contact accepts "" for firstName, so the INSERT must succeed too.
        postContact("2", "").andExpect(status().isCreated());
        assertEquals(2, count("contacts"));
    }
}
