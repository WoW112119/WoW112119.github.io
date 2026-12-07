package com.snhu.contactapi.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.service.ContactService;
import com.snhu.contactapi.service.TaskService;
import com.snhu.contactapi.store.ContactStore;
import com.snhu.contactapi.store.TaskStore;

/**
 * The Milestone 3 min-heap over PostgreSQL: tasks written through TaskService
 * survive a restart and come back out in exactly the same urgency order.
 *
 * A "restart" is simulated by building a second TaskService over the same
 * database-backed stores and calling its startup hook, which is what Spring
 * calls when the application starts.
 */
@SpringBootTest
@Import(PostgresTestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
public class TaskHeapReloadIntegrationTest {

    /** Has a microsecond fraction on purpose: it must survive the round trip exactly. */
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 21, 12, 0, 0, 123_456_000);

    @Autowired private TaskService taskService;
    @Autowired private ContactService contactService;
    @Autowired private TaskStore taskStore;
    @Autowired private ContactStore contactStore;
    @Autowired private TransactionOperations tx;
    @Autowired private DataSource dataSource;

    private JdbcClient jdbc;

    @BeforeEach
    public void cleanDatabase() {
        jdbc = JdbcClient.create(dataSource);
        jdbc.sql("DELETE FROM tasks").update();
        jdbc.sql("DELETE FROM contacts").update();
        taskService.reloadFromStore();   // the shared bean's heap must match the now-empty tables
    }

    private static Task task(String id, String contactId, int priority, LocalDateTime createdAt, int dueInDays) {
        return new Task(id, contactId, "Task " + id, "Description of " + id, priority,
                createdAt.plusDays(dueInDays), createdAt);
    }

    private TaskService restartedService() {
        TaskService restarted = new TaskService(taskStore, contactStore, tx);
        restarted.afterSingletonsInstantiated();   // the startup hook Spring calls
        return restarted;
    }

    private long countTasks() {
        return jdbc.sql("SELECT count(*) FROM tasks").query(Long.class).single();
    }

    private static void assertSameTask(Task expected, Task actual) {
        assertNotNull(actual, "Missing after reload: " + expected.getTaskId());
        assertEquals(expected.getTaskId(), actual.getTaskId());
        assertEquals(expected.getContactId(), actual.getContactId());
        assertEquals(expected.getName(), actual.getName());
        assertEquals(expected.getDescription(), actual.getDescription());
        assertEquals(expected.getBasePriority(), actual.getBasePriority());
        assertEquals(expected.getDeadline(), actual.getDeadline());
        assertEquals(expected.getCreatedAt(), actual.getCreatedAt());
    }

    @Test
    @DisplayName("Restart: every task is reloaded unchanged and drains in the same urgency order")
    public void testTasksSurviveRestartInTheSameOrder() {
        contactService.addContact(new Contact("C1", "Jane", "Smith", "9876543210", "456 Oak Ave"));

        // MID, TIE_A and TIE_B all have the same priorityKey (priority 3, due 7 days
        // after T0, with TIE_A created 1 s later and due 1 s earlier). The order
        // among them comes from the tie-breakers: earlier createdAt first (TIE_A
        // last), then taskId ("MID" < "TIE_B"). Both must still hold after the
        // values have been through PostgreSQL.
        List<Task> tasks = List.of(
                task("LOW", null, 5, T0, 30),
                task("HIGH", "C1", 1, T0, 1),
                task("MID", "C1", 3, T0, 7),
                task("AGED", null, 4, T0.minusDays(20), 30),     // waited long: aging makes it most urgent
                new Task("TIE_A", null, "Task TIE_A", "Description of TIE_A", 3,
                        T0.plusDays(7).minusSeconds(1), T0.plusSeconds(1)),
                task("TIE_B", null, 3, T0, 7),
                task("GONE", null, 1, T0, 1));
        tasks.forEach(t -> assertTrue(taskService.addTask(t)));
        assertTrue(taskService.deleteTask("GONE"));

        List<String> expectedOrder = tasks.stream()
                .filter(t -> !t.getTaskId().equals("GONE"))
                .sorted(TaskService.URGENCY_ORDER)
                .map(Task::getTaskId)
                .toList();

        TaskService restarted = restartedService();

        assertEquals(6, restarted.size());
        assertNull(restarted.getTask("GONE"), "A deleted task must stay deleted after a restart");
        for (Task original : tasks) {
            if (!original.getTaskId().equals("GONE")) {
                assertSameTask(original, restarted.getTask(original.getTaskId()));
            }
        }

        List<String> drained = new ArrayList<>();
        Task next;
        while ((next = restarted.getNextUrgentTask()) != null) {
            drained.add(next.getTaskId());
        }
        assertEquals(expectedOrder, drained);
        assertEquals(List.of("AGED", "HIGH", "MID", "TIE_B", "TIE_A", "LOW"), drained);
        assertEquals(0, countTasks(), "Claiming must delete each task's row");
    }

    @Test
    @DisplayName("Startup loads rows that were already in the database")
    public void testStartupLoadsExistingRows() {
        // Written directly with SQL (bound parameters), as if left by an earlier run.
        jdbc.sql("""
                INSERT INTO tasks (task_id, contact_id, name, description, base_priority, deadline, created_at)
                VALUES (?, NULL, ?, ?, ?, ?, ?)
                """)
                .params("SQL1", "From SQL", "Inserted before startup", 2, T0.plusDays(2), T0)
                .update();

        TaskService restarted = restartedService();

        assertEquals(1, restarted.size());
        assertEquals("SQL1", restarted.peekNextUrgentTask().getTaskId());
        assertEquals(T0, restarted.getTask("SQL1").getCreatedAt());
    }

    @Test
    @DisplayName("Claim skips a task whose row was deleted outside the service")
    public void testClaimSkipsRowDeletedOutsideTheService() {
        taskService.addTask(task("FIRST", null, 1, T0, 1));
        taskService.addTask(task("SECOND", null, 2, T0, 2));

        jdbc.sql("DELETE FROM tasks WHERE task_id = ?").param("FIRST").update();

        assertEquals("SECOND", taskService.getNextUrgentTask().getTaskId());
        assertNull(taskService.getNextUrgentTask());
        assertEquals(0, countTasks());
    }
}
