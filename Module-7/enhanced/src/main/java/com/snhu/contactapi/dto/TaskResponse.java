package com.snhu.contactapi.dto;

import java.time.LocalDateTime;

import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.service.TaskService;

/**
 * JSON representation of a task.
 *
 * effectiveWeight is the task's urgency score (in seconds, lower = more
 * urgent) at the moment the response was built. It explains why a task is
 * at the front of the queue, and it decreases over time as the deadline
 * nears and the task ages.
 */
public record TaskResponse(
        String taskId,
        String contactId,
        String name,
        String description,
        int basePriority,
        LocalDateTime deadline,
        LocalDateTime createdAt,
        long effectiveWeight) {

    public static TaskResponse from(Task task, LocalDateTime now) {
        return new TaskResponse(
                task.getTaskId(),
                task.getContactId(),
                task.getName(),
                task.getDescription(),
                task.getBasePriority(),
                task.getDeadline(),
                task.getCreatedAt(),
                TaskService.calculateEffectiveWeight(task, now));
    }
}
