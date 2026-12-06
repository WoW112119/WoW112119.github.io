package com.snhu.contactapi.model;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Boundary and validation tests for Task.
 *
 * All times are fixed (no LocalDateTime.now()), so every test is deterministic.
 */
public class TaskTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 21, 12, 0);
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private static final LocalDateTime DEADLINE = NOW.plusDays(7);

    /** Builds a valid task, using the fixed clock and an explicit createdAt. */
    private static Task task(String taskId, String contactId, String name, String description,
                             int priority, LocalDateTime deadline) {
        return new Task(taskId, contactId, name, description, priority, deadline, NOW, FIXED_CLOCK);
    }

    private static Task validTask() {
        return task("T1", "C1", "Write report", "Draft the milestone report", 3, DEADLINE);
    }

    // ---------- Valid construction ----------

    @Test
    public void testValidTaskStoresAllFields() {
        Task t = validTask();
        assertEquals("T1", t.getTaskId());
        assertEquals("C1", t.getContactId());
        assertEquals("Write report", t.getName());
        assertEquals("Draft the milestone report", t.getDescription());
        assertEquals(3, t.getBasePriority());
        assertEquals(DEADLINE, t.getDeadline());
        assertEquals(NOW, t.getCreatedAt());
    }

    @Test
    public void testMaximumLengthsAreAccepted() {
        assertDoesNotThrow(() -> task(
                "1234567890",                                          // 10
                "1234567890",                                          // 10
                "12345678901234567890",                                // 20
                "12345678901234567890123456789012345678901234567890",  // 50
                3, DEADLINE));
    }

    // ---------- taskId ----------

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "12345678901"})   // blank, whitespace, 11 chars
    public void testInvalidTaskIdIsRejected(String taskId) {
        assertThrows(IllegalArgumentException.class,
                () -> task(taskId, "C1", "Name", "Description", 3, DEADLINE));
    }

    // ---------- contactId (optional) ----------

    @Test
    public void testNullContactIdIsAllowed() {
        Task t = task("T1", null, "Name", "Description", 3, DEADLINE);
        assertNull(t.getContactId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "12345678901"})   // present but blank, or 11 chars
    public void testInvalidContactIdIsRejected(String contactId) {
        assertThrows(IllegalArgumentException.class,
                () -> task("T1", contactId, "Name", "Description", 3, DEADLINE));
    }

    // ---------- name ----------

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "123456789012345678901"})   // 21 chars
    public void testInvalidNameIsRejected(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> task("T1", "C1", name, "Description", 3, DEADLINE));
    }

    // ---------- description ----------

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "123456789012345678901234567890123456789012345678901"})   // 51 chars
    public void testInvalidDescriptionIsRejected(String description) {
        assertThrows(IllegalArgumentException.class,
                () -> task("T1", "C1", "Name", description, 3, DEADLINE));
    }

    // ---------- basePriority ----------

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5})
    public void testPriorityInRangeIsAccepted(int priority) {
        assertEquals(priority, task("T1", "C1", "Name", "Description", priority, DEADLINE).getBasePriority());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6, -1, Integer.MIN_VALUE, Integer.MAX_VALUE})
    public void testPriorityOutOfRangeIsRejected(int priority) {
        assertThrows(IllegalArgumentException.class,
                () -> task("T1", "C1", "Name", "Description", priority, DEADLINE));
    }

    // ---------- deadline ----------

    @Test
    public void testNullDeadlineIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> task("T1", "C1", "Name", "Description", 3, null));
    }

    @Test
    public void testDeadlineEqualToCreatedAtIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> task("T1", "C1", "Name", "Description", 3, NOW));
    }

    @Test
    public void testDeadlineBeforeCreatedAtIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> task("T1", "C1", "Name", "Description", 3, NOW.minusMinutes(1)));
    }

    @Test
    public void testDeadlineOneNanosecondAfterCreatedAtIsAccepted() {
        assertDoesNotThrow(() -> task("T1", "C1", "Name", "Description", 3, NOW.plusNanos(1)));
    }

    @Test
    public void testOverdueTaskIsStillValid() {
        // Created a month ago with a deadline a week ago: overdue, but valid.
        // The deadline is compared with createdAt, not with the current time.
        LocalDateTime createdLastMonth = NOW.minusMonths(1);
        assertDoesNotThrow(() -> new Task("T1", "C1", "Name", "Description", 3,
                NOW.minusWeeks(1), createdLastMonth, FIXED_CLOCK));
    }

    // ---------- createdAt ----------

    @Test
    public void testNullCreatedAtDefaultsToClockTime() {
        Task t = new Task("T1", "C1", "Name", "Description", 3, DEADLINE, null, FIXED_CLOCK);
        assertEquals(NOW, t.getCreatedAt());
    }

    @Test
    public void testNullCreatedAtWithSystemClockUsesCurrentTime() {
        LocalDateTime before = LocalDateTime.now();
        Task t = new Task("T1", "C1", "Name", "Description", 3, before.plusDays(1), null);
        LocalDateTime after = LocalDateTime.now();

        assertFalse(t.getCreatedAt().isBefore(before));
        assertFalse(t.getCreatedAt().isAfter(after));
    }

    @Test
    public void testDefaultedCreatedAtMustStillBeBeforeDeadline() {
        // createdAt defaults to NOW, so a deadline before NOW is rejected.
        assertThrows(IllegalArgumentException.class,
                () -> new Task("T1", "C1", "Name", "Description", 3, NOW.minusDays(1), null, FIXED_CLOCK));
    }

    @Test
    public void testNullClockIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Task("T1", "C1", "Name", "Description", 3, DEADLINE, NOW, null));
    }

    // ---------- Error messages ----------

    @Test
    public void testErrorMessageNamesTheInvalidField() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> task("T1", "C1", "Name", "Description", 9, DEADLINE));
        assertEquals("Invalid base priority: must be between 1 and 5", ex.getMessage());
    }

    // ---------- equals / hashCode ----------

    @Test
    public void testTasksWithSameIdAreEqual() {
        Task a = validTask();
        Task b = task("T1", null, "Other name", "Other description", 5, DEADLINE.plusDays(1));
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testTasksWithDifferentIdsAreNotEqual() {
        assertNotEquals(validTask(), task("T2", "C1", "Write report", "Draft the milestone report", 3, DEADLINE));
    }

    @Test
    public void testTaskIsNotEqualToNullOrOtherTypes() {
        Task t = validTask();
        assertNotEquals(null, t);
        assertNotEquals("T1", t);
    }

    // ---------- Immutability ----------

    @Test
    public void testTaskHasNoSetters() {
        for (var method : Task.class.getMethods()) {
            assertFalse(method.getName().startsWith("set"),
                    "Task must be immutable, but has setter: " + method.getName());
        }
    }
}
