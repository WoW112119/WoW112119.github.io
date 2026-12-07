package com.snhu.contactapi.controller;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.transaction.support.TransactionOperations;

import com.snhu.contactapi.exception.GlobalExceptionHandler;
import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.service.TaskService;
import com.snhu.contactapi.store.InMemoryContactStore;
import com.snhu.contactapi.store.InMemoryTaskStore;

/**
 * Tests the HTTP layer for tasks: request mapping, JSON handling, status codes,
 * and the queue endpoints. A fresh TaskService and a controllable clock are
 * created for every test, so tests are isolated and deterministic.
 */
public class TaskControllerTest {

    /** "Now" for every test: 2026-11-21T12:00 UTC. */
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 21, 12, 0);
    private static final long DAY = Duration.ofDays(1).toSeconds();

    /** A clock the test can move forward. */
    private static final class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant start) {
            this.instant = start;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { throw new UnsupportedOperationException(); }
        @Override public Instant instant() { return instant; }
    }

    private MutableClock clock;
    private MockMvc mockMvc;

    @BeforeEach
    public void setUp() {
        clock = new MutableClock(T0.toInstant(ZoneOffset.UTC));

        // Tasks are linked to contact C1 (see json()), and the tasks table's
        // foreign key requires that contact to exist, so create it first.
        InMemoryContactStore contacts = new InMemoryContactStore();
        contacts.insert(new Contact("C1", "Jane", "Smith", "9876543210", "456 Oak Ave"));
        TaskService service = new TaskService(new InMemoryTaskStore(), contacts,
                TransactionOperations.withoutTransaction());

        mockMvc = MockMvcBuilders
                .standaloneSetup(new TaskController(service, clock))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static String json(String id, int priority, String deadline) {
        return """
                {"taskId":"%s","contactId":"C1","name":"Task %s",
                 "description":"Description of %s","basePriority":%d,"deadline":"%s"}
                """.formatted(id, id, id, priority, deadline);
    }

    private ResultActions postTask(String body) throws Exception {
        return mockMvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** Creates a task due the given number of days after T0. */
    private void createTask(String id, int priority, int dueInDays) throws Exception {
        postTask(json(id, priority, T0.plusDays(dueInDays).toString())).andExpect(status().isCreated());
    }

    // ---------- POST /api/tasks ----------

    @Test
    public void testCreateTaskReturns201WithLocationAndBody() throws Exception {
        postTask(json("T1", 3, "2026-11-28T12:00:00"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/tasks/T1")))
                .andExpect(jsonPath("$.taskId").value("T1"))
                .andExpect(jsonPath("$.contactId").value("C1"))
                .andExpect(jsonPath("$.name").value("Task T1"))
                .andExpect(jsonPath("$.description").value("Description of T1"))
                .andExpect(jsonPath("$.basePriority").value(3))
                .andExpect(jsonPath("$.deadline").value("2026-11-28T12:00:00"))
                .andExpect(jsonPath("$.createdAt").value("2026-11-21T12:00:00"))   // from the server clock
                .andExpect(jsonPath("$.effectiveWeight").value(10 * DAY));        // 3 days + 7 days remaining
    }

    @Test
    public void testCreateTaskWithoutContactIdIsAllowed() throws Exception {
        postTask("""
                {"taskId":"T1","name":"Name","description":"Description",
                 "basePriority":2,"deadline":"2026-11-28T12:00:00"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contactId").doesNotExist());
    }

    @Test
    public void testClientCannotSetCreatedAt() throws Exception {
        // A backdated createdAt would make the task look old and jump the queue through aging.
        postTask("""
                {"taskId":"T1","name":"Name","description":"Description","basePriority":3,
                 "deadline":"2026-11-28T12:00:00","createdAt":"2020-01-01T00:00:00"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").value("2026-11-21T12:00:00"));
    }

    @Test
    public void testCreateDuplicateTaskReturns409() throws Exception {
        createTask("T1", 3, 7);

        postTask(json("T1", 1, "2026-11-22T12:00:00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A task with ID 'T1' already exists"));
    }

    @Test
    public void testInvalidPriorityReturns400() throws Exception {
        postTask(json("T1", 9, "2026-11-28T12:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid base priority: must be between 1 and 5"));
    }

    @Test
    public void testMissingPriorityReturns400() throws Exception {
        postTask("""
                {"taskId":"T1","name":"Name","description":"Description","deadline":"2026-11-28T12:00:00"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid base priority: required"));
    }

    @Test
    public void testBlankNameReturns400() throws Exception {
        postTask("""
                {"taskId":"T1","name":"   ","description":"Description",
                 "basePriority":3,"deadline":"2026-11-28T12:00:00"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid task name: must be non-blank and at most 20 characters"));
    }

    @Test
    public void testMissingDeadlineReturns400() throws Exception {
        postTask("""
                {"taskId":"T1","name":"Name","description":"Description","basePriority":3}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid deadline: must not be null"));
    }

    @Test
    public void testDeadlineInThePastReturns400() throws Exception {
        // createdAt is the server's "now", so a past deadline is before createdAt.
        postTask(json("T1", 3, "2026-11-20T12:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid deadline: must be after the creation time"));
    }

    @Test
    public void testMalformedDeadlineReturns400() throws Exception {
        postTask(json("T1", 3, "next tuesday"))
                .andExpect(status().isBadRequest());
    }

    @Test
    public void testMalformedJsonReturns400() throws Exception {
        postTask("{not valid json")
                .andExpect(status().isBadRequest());
    }

    @Test
    public void testUnknownContactIdReturns400() throws Exception {
        postTask("""
                {"taskId":"T1","contactId":"NOPE","name":"Task","description":"Description",
                 "basePriority":3,"deadline":"2026-11-28T12:00:00"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Invalid contact ID: no contact with that ID exists"));

        mockMvc.perform(get("/api/tasks/T1")).andExpect(status().isNotFound());
    }

    @Test
    public void testSubMicrosecondTimesAreTruncatedToDatabasePrecision() throws Exception {
        // PostgreSQL keeps microseconds, so the API must not hand out (or queue)
        // a value with more precision than will survive a restart.
        clock.advance(Duration.ofNanos(123_456_789));
        postTask(json("T1", 3, "2026-11-28T12:00:00.987654321"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").value("2026-11-21T12:00:00.123456"))
                .andExpect(jsonPath("$.deadline").value("2026-11-28T12:00:00.987654"));
    }

    // ---------- GET /api/tasks/{id} ----------

    @Test
    public void testGetExistingTaskReturns200() throws Exception {
        createTask("T1", 2, 3);

        mockMvc.perform(get("/api/tasks/T1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("T1"))
                .andExpect(jsonPath("$.basePriority").value(2));
    }

    @Test
    public void testGetMissingTaskReturns404() throws Exception {
        mockMvc.perform(get("/api/tasks/NOPE"))
                .andExpect(status().isNotFound());
    }

    @Test
    public void testTasksNamedNextAndQueueDontCollideWithQueueEndpoints() throws Exception {
        createTask("next", 5, 30);
        createTask("queue", 5, 30);
        createTask("URGENT", 1, 1);

        mockMvc.perform(get("/api/tasks/next"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("next"));
        mockMvc.perform(get("/api/tasks/queue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("queue"));
        mockMvc.perform(get("/api/tasks/queue/next"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId").value("URGENT"));
        mockMvc.perform(delete("/api/tasks/next"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/tasks/queue/next"))      // queue untouched by deleting "next"
                .andExpect(jsonPath("$.taskId").value("URGENT"));
    }

    // ---------- GET /api/tasks/queue/next (peek) ----------

    @Test
    public void testPeekOnEmptyQueueReturns204() throws Exception {
        mockMvc.perform(get("/api/tasks/queue/next"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    public void testPeekReturnsMostUrgentWithoutRemovingIt() throws Exception {
        createTask("LOW", 5, 7);
        createTask("HIGH", 1, 7);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/api/tasks/queue/next"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.taskId").value("HIGH"));
        }
        mockMvc.perform(get("/api/tasks/HIGH"))
                .andExpect(status().isOk());
    }

    @Test
    public void testEffectiveWeightDecreasesAsTimePasses() throws Exception {
        createTask("T1", 3, 7);

        mockMvc.perform(get("/api/tasks/queue/next"))
                .andExpect(jsonPath("$.effectiveWeight").value(10 * DAY));

        // One hour later: 1 hour less remaining + 1 hour more waiting = 2 hours lower.
        clock.advance(Duration.ofHours(1));
        mockMvc.perform(get("/api/tasks/queue/next"))
                .andExpect(jsonPath("$.effectiveWeight").value(10 * DAY - 7_200));
    }

    // ---------- POST /api/tasks/queue/claim ----------

    @Test
    public void testClaimOnEmptyQueueReturns204() throws Exception {
        mockMvc.perform(post("/api/tasks/queue/claim"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    public void testClaimReturnsTasksInUrgencyOrderAndRemovesThem() throws Exception {
        createTask("LOW", 5, 7);
        createTask("HIGH", 1, 7);
        createTask("MID", 3, 7);

        mockMvc.perform(post("/api/tasks/queue/claim")).andExpect(jsonPath("$.taskId").value("HIGH"));
        mockMvc.perform(post("/api/tasks/queue/claim")).andExpect(jsonPath("$.taskId").value("MID"));
        mockMvc.perform(post("/api/tasks/queue/claim")).andExpect(jsonPath("$.taskId").value("LOW"));
        mockMvc.perform(post("/api/tasks/queue/claim")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tasks/HIGH")).andExpect(status().isNotFound());
    }

    // ---------- DELETE /api/tasks/{id} ----------

    @Test
    public void testDeleteTaskReturns204ThenGetReturns404() throws Exception {
        createTask("T1", 3, 7);

        mockMvc.perform(delete("/api/tasks/T1"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/tasks/T1"))
                .andExpect(status().isNotFound());
    }

    @Test
    public void testDeleteMissingTaskReturns404() throws Exception {
        mockMvc.perform(delete("/api/tasks/NOPE"))
                .andExpect(status().isNotFound());
    }

    @Test
    public void testDeletedTaskIsNotReturnedByQueue() throws Exception {
        createTask("URGENT", 1, 1);
        createTask("LATER", 5, 30);

        mockMvc.perform(delete("/api/tasks/URGENT")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tasks/queue/next")).andExpect(jsonPath("$.taskId").value("LATER"));
        mockMvc.perform(post("/api/tasks/queue/claim")).andExpect(jsonPath("$.taskId").value("LATER"));
        mockMvc.perform(post("/api/tasks/queue/claim")).andExpect(status().isNoContent());
    }

    @Test
    public void testUnsupportedMethodReturns405() throws Exception {
        // DELETE on the queue is deliberately not supported (claiming is POST).
        mockMvc.perform(delete("/api/tasks/queue/next"))
                .andExpect(status().isMethodNotAllowed());
    }
}
