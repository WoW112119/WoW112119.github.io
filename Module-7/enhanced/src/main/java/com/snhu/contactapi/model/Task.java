package com.snhu.contactapi.model;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * A task with a priority and a deadline.
 *
 * Task is immutable: every field is final and there are no setters. This
 * matters for the priority-based data structures built on top of it. If a
 * task's priority or deadline could change while it sits inside a heap
 * (e.g. java.util.PriorityQueue), the heap would not re-order itself and
 * would silently return tasks in the wrong order. To "update" a task, build
 * a new Task and replace the old one.
 *
 * Ordering rules are intentionally NOT defined here (Task does not implement
 * Comparable); they belong in a separate Comparator so they can be tested
 * and changed independently of the model.
 *
 * Two tasks are equal when they have the same taskId.
 */
public final class Task {

    public static final int MAX_ID_LENGTH = 10;
    public static final int MAX_NAME_LENGTH = 20;
    public static final int MAX_DESCRIPTION_LENGTH = 50;
    /** Highest urgency. */
    public static final int MIN_PRIORITY = 1;
    /** Lowest urgency. */
    public static final int MAX_PRIORITY = 5;

    private final String taskId;        // required, non-blank, max 10 chars
    private final String contactId;     // optional (null); if present, non-blank, max 10 chars
    private final String name;          // required, non-blank, max 20 chars
    private final String description;   // required, non-blank, max 50 chars
    private final int basePriority;     // 1 (highest urgency) to 5 (lowest)
    private final LocalDateTime deadline;   // required, must be after createdAt
    private final LocalDateTime createdAt;  // defaults to the current time if null

    /**
     * Creates a task. If createdAt is null, the current system time is used.
     *
     * @throws IllegalArgumentException if any field is invalid
     */
    public Task(String taskId, String contactId, String name, String description,
                int basePriority, LocalDateTime deadline, LocalDateTime createdAt) {
        this(taskId, contactId, name, description, basePriority, deadline, createdAt,
                Clock.systemDefaultZone());
    }

    /**
     * Creates a task. If createdAt is null, the current time is read from the
     * given clock. Tests pass a fixed Clock so time-based behavior is
     * deterministic.
     *
     * @throws IllegalArgumentException if any field is invalid or clock is null
     */
    public Task(String taskId, String contactId, String name, String description,
                int basePriority, LocalDateTime deadline, LocalDateTime createdAt,
                Clock clock) {
        if (isBlank(taskId) || taskId.length() > MAX_ID_LENGTH) {
            throw new IllegalArgumentException(
                    "Invalid task ID: must be non-blank and at most " + MAX_ID_LENGTH + " characters");
        }
        if (contactId != null && (contactId.isBlank() || contactId.length() > MAX_ID_LENGTH)) {
            throw new IllegalArgumentException(
                    "Invalid contact ID: if present, must be non-blank and at most " + MAX_ID_LENGTH + " characters");
        }
        if (isBlank(name) || name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException(
                    "Invalid task name: must be non-blank and at most " + MAX_NAME_LENGTH + " characters");
        }
        if (isBlank(description) || description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException(
                    "Invalid task description: must be non-blank and at most " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        if (basePriority < MIN_PRIORITY || basePriority > MAX_PRIORITY) {
            throw new IllegalArgumentException(
                    "Invalid base priority: must be between " + MIN_PRIORITY + " and " + MAX_PRIORITY);
        }
        if (deadline == null) {
            throw new IllegalArgumentException("Invalid deadline: must not be null");
        }
        if (clock == null) {
            throw new IllegalArgumentException("Clock must not be null");
        }

        LocalDateTime created = (createdAt != null) ? createdAt : LocalDateTime.now(clock);

        // Compared with createdAt, not with "now": a task that later becomes
        // overdue must still be valid when it is rebuilt (e.g. on update).
        if (!deadline.isAfter(created)) {
            throw new IllegalArgumentException("Invalid deadline: must be after the creation time");
        }

        this.taskId = taskId;
        this.contactId = contactId;
        this.name = name;
        this.description = description;
        this.basePriority = basePriority;
        this.deadline = deadline;
        this.createdAt = created;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getTaskId() {
        return taskId;
    }

    /** @return the linked contact's ID, or null if the task isn't linked to a contact */
    public String getContactId() {
        return contactId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public int getBasePriority() {
        return basePriority;
    }

    public LocalDateTime getDeadline() {
        return deadline;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** Tasks are equal when their task IDs are equal. */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Task)) {
            return false;
        }
        return taskId.equals(((Task) o).taskId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(taskId);
    }

    @Override
    public String toString() {
        return "Task{taskId='" + taskId + "', contactId=" + (contactId == null ? "null" : "'" + contactId + "'")
                + ", name='" + name + "', basePriority=" + basePriority
                + ", deadline=" + deadline + ", createdAt=" + createdAt + "}";
    }
}
