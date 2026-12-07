package com.snhu.contactapi.store.jpa;

import com.snhu.contactapi.model.Task;

/** Converts between the immutable Task domain class and its database row. */
final class TaskMapper {

    private TaskMapper() {
    }

    static TaskEntity toEntity(Task task) {
        return new TaskEntity(
                task.getTaskId(),
                task.getContactId(),
                task.getName(),
                task.getDescription(),
                task.getBasePriority(),
                task.getDeadline(),
                task.getCreatedAt());
    }

    /**
     * Rebuilds the Task through its constructor, so every validation rule runs
     * again. createdAt is always stored, so the constructor never falls back
     * to the current time.
     */
    static Task toDomain(TaskEntity entity) {
        return new Task(
                entity.getTaskId(),
                entity.getContactId(),
                entity.getName(),
                entity.getDescription(),
                entity.getBasePriority(),
                entity.getDeadline(),
                entity.getCreatedAt());
    }
}
