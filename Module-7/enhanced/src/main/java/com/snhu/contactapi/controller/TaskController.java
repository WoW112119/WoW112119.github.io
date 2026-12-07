package com.snhu.contactapi.controller;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.snhu.contactapi.dto.TaskRequest;
import com.snhu.contactapi.dto.TaskResponse;
import com.snhu.contactapi.exception.DuplicateTaskException;
import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.service.TaskService;

/**
 * REST endpoints for tasks and the urgency queue.
 *
 * The queue operations live under /queue/... (two path segments) so they can
 * never collide with /{id}: "next" and "queue" are valid task IDs.
 *
 * Claiming uses POST, not DELETE. DELETE must be idempotent (clients and
 * proxies may resend it automatically), but "remove the next task" removes a
 * different task each time, so a retried DELETE would silently consume a
 * second task.
 *
 * Error responses (see GlobalExceptionHandler):
 *   400 Bad Request - a field fails Task's validation rules, malformed JSON/date,
 *                     or contactId names a contact that doesn't exist
 *   404 Not Found   - no task with the given ID
 *   409 Conflict    - POST with an ID that already exists
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;
    private final Clock clock;

    public TaskController(TaskService taskService, Clock clock) {
        this.taskService = taskService;
        this.clock = clock;
    }

    /** Creates a task. createdAt is set by the server. Returns 201 with a Location header. */
    @PostMapping
    public ResponseEntity<TaskResponse> addTask(@RequestBody TaskRequest request) {
        if (request.basePriority() == null) {
            throw new IllegalArgumentException("Invalid base priority: required");
        }
        // PostgreSQL stores timestamps to the microsecond. Both times are
        // truncated to that precision before the task is built, so the task in
        // the heap is identical to the one that will be reloaded from the
        // database after a restart (same createdAt, so the same tie-break order).
        LocalDateTime createdAt = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        LocalDateTime deadline = request.deadline() == null
                ? null
                : request.deadline().truncatedTo(ChronoUnit.MICROS);

        // Constructing the Task runs all validation rules (400 on failure).
        Task task = new Task(
                request.taskId(),
                request.contactId(),
                request.name(),
                request.description(),
                request.basePriority(),
                deadline,
                createdAt,  // set by the server, never by the client
                clock);

        if (!taskService.addTask(task)) {
            throw new DuplicateTaskException(task.getTaskId());
        }

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(task.getTaskId())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(task));
    }

    /** Returns the task, or 404 if it doesn't exist. */
    @GetMapping("/{id}")
    public ResponseEntity<TaskResponse> getTask(@PathVariable String id) {
        Task task = taskService.getTask(id);
        return task != null ? ResponseEntity.ok(toResponse(task)) : ResponseEntity.notFound().build();
    }

    /** Returns the most urgent task without removing it, or 204 if the queue is empty. */
    @GetMapping("/queue/next")
    public ResponseEntity<TaskResponse> peekNextTask() {
        Task task = taskService.peekNextUrgentTask();
        return task != null ? ResponseEntity.ok(toResponse(task)) : ResponseEntity.noContent().build();
    }

    /** Removes and returns the most urgent task, or 204 if the queue is empty. */
    @PostMapping("/queue/claim")
    public ResponseEntity<TaskResponse> claimNextTask() {
        Task task = taskService.getNextUrgentTask();
        return task != null ? ResponseEntity.ok(toResponse(task)) : ResponseEntity.noContent().build();
    }

    /** Deletes the task. Returns 204, or 404 if it doesn't exist. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable String id) {
        return taskService.deleteTask(id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    private TaskResponse toResponse(Task task) {
        return TaskResponse.from(task, LocalDateTime.now(clock));
    }
}
