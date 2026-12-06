package com.snhu.contactapi.dto;

import java.time.LocalDateTime;

/**
 * JSON body for POST /api/tasks.
 *
 * createdAt is intentionally absent: the server sets it from its clock, so
 * clients can't backdate tasks to jump the queue through aging.
 * basePriority is an Integer (not int) so a missing value is reported as
 * missing instead of silently becoming 0.
 * deadline uses ISO-8601 local date-time format, e.g. "2026-11-28T17:00:00".
 * Field validation is enforced by the Task model.
 */
public record TaskRequest(
        String taskId,
        String contactId,
        String name,
        String description,
        Integer basePriority,
        LocalDateTime deadline) {
}
