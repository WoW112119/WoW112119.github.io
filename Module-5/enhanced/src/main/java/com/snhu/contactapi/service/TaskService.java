package com.snhu.contactapi.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

import org.springframework.stereotype.Service;

import com.snhu.contactapi.model.Task;

/**
 * Schedules tasks by urgency using a min-heap (PriorityQueue) plus a hash map.
 *
 * <h2>Effective weight (lower = more urgent)</h2>
 * <pre>
 *   weight(task, now) = P * basePriority                  (each priority level is worth P seconds)
 *                     + (deadline - now)                   (time remaining; negative when overdue)
 *                     - A * (now - createdAt)              (aging: waiting lowers the weight)
 * </pre>
 * All times are in epoch seconds.
 *
 * <h2>Why the heap stays correct as time passes</h2>
 * A heap orders its elements when they are inserted and never re-checks them,
 * so it cannot be keyed directly on a weight that changes with "now".
 * Rearranging the formula separates the parts:
 * <pre>
 *   weight(task, now) = [P * basePriority + deadline + A * createdAt]  -  (1 + A) * now
 *                       \_____________ priorityKey(task) _____________/     \__ same for every task __/
 * </pre>
 * The second term shifts every task's weight by the same amount at any given
 * moment, so it never changes their relative order. The heap is therefore
 * keyed on priorityKey(task), which is fixed per task, and extraction order
 * always matches the current effective weights: true O(log n), with no
 * re-heapifying. This only holds while the weight is LINEAR in time; a
 * non-linear urgency curve would need a different structure.
 *
 * <h2>Complexity</h2>
 * <ul>
 *   <li>addTask: O(log n) heap insert + O(1) map insert</li>
 *   <li>getTask: O(1)</li>
 *   <li>getNextUrgentTask / peekNextUrgentTask: O(log n) amortized</li>
 *   <li>deleteTask: O(1) map removal + amortized O(log n) heap cleanup (lazy deletion)</li>
 * </ul>
 *
 * <h2>Lazy deletion</h2>
 * PriorityQueue.remove(Object) is O(n), so deleteTask only removes the task
 * from the map. Stale heap entries are discarded when they reach the top of
 * the heap. An entry is current only if the map holds that exact object, so a
 * deleted task can't come back if its ID is reused. If stale entries pile up,
 * the heap is rebuilt from the map.
 *
 * <h2>Thread safety</h2>
 * The map and the heap must always change together, so every public method
 * is synchronized on this service.
 */
@Service
public class TaskService {

    /** Seconds of deadline distance that one priority level is worth: 1 day. */
    public static final long PRIORITY_WEIGHT_SECONDS = 86_400;

    /** Aging rate: each second waited cancels this many seconds of deadline distance. */
    public static final long AGING_FACTOR = 1;

    /**
     * Heap order: priorityKey, then earlier createdAt (first come, first served
     * among equals), then taskId, so the order is always deterministic.
     */
    public static final Comparator<Task> URGENCY_ORDER =
            Comparator.comparingLong(TaskService::priorityKey)
                    .thenComparing(Task::getCreatedAt)
                    .thenComparing(Task::getTaskId);

    /** Rebuild the heap once stale entries exceed this many beyond the live task count. */
    private static final int COMPACTION_SLACK = 32;

    private final Map<String, Task> tasks = new HashMap<>();
    private final PriorityQueue<Task> heap;

    public TaskService() {
        this(URGENCY_ORDER);
    }

    /** For tests: lets the benchmark wrap URGENCY_ORDER to count comparisons. */
    TaskService(Comparator<Task> order) {
        this.heap = new PriorityQueue<>(order);
    }

    /**
     * The time-independent part of a task's effective weight. Ordering tasks
     * by this key is equivalent to ordering them by calculateEffectiveWeight
     * at any single moment.
     */
    public static long priorityKey(Task task) {
        return PRIORITY_WEIGHT_SECONDS * task.getBasePriority()
                + epochSeconds(task.getDeadline())
                + AGING_FACTOR * epochSeconds(task.getCreatedAt());
    }

    /**
     * The task's effective weight at the given moment, in seconds. Lower means
     * more urgent. Equal to priorityKey(task) - (1 + AGING_FACTOR) * now.
     */
    public static long calculateEffectiveWeight(Task task, LocalDateTime now) {
        long nowSeconds = epochSeconds(now);
        long timeRemaining = epochSeconds(task.getDeadline()) - nowSeconds;
        long timeWaiting = nowSeconds - epochSeconds(task.getCreatedAt());
        return PRIORITY_WEIGHT_SECONDS * task.getBasePriority()
                + timeRemaining
                - AGING_FACTOR * timeWaiting;
    }

    private static long epochSeconds(LocalDateTime time) {
        // UTC is used only as a fixed reference; the formula depends on
        // differences between times, so any fixed offset gives the same order.
        return time.toEpochSecond(ZoneOffset.UTC);
    }

    /** @return true if added; false if the task is null or its ID already exists */
    public synchronized boolean addTask(Task task) {
        if (task == null || tasks.containsKey(task.getTaskId())) {
            return false;
        }
        tasks.put(task.getTaskId(), task);
        heap.offer(task);
        return true;
    }

    /** @return the task, or null if there is no task with that ID */
    public synchronized Task getTask(String taskId) {
        return taskId == null ? null : tasks.get(taskId);
    }

    /** @return the number of tasks currently scheduled */
    public synchronized int size() {
        return tasks.size();
    }

    /** Removes and returns the most urgent task, or null if there are none. */
    public synchronized Task getNextUrgentTask() {
        discardStaleTop();
        Task next = heap.poll();
        if (next != null) {
            tasks.remove(next.getTaskId());
        }
        return next;
    }

    /** Returns the most urgent task without removing it, or null if there are none. */
    public synchronized Task peekNextUrgentTask() {
        discardStaleTop();
        return heap.peek();
    }

    /** @return true if the task was deleted; false if there was no task with that ID */
    public synchronized boolean deleteTask(String taskId) {
        if (taskId == null || tasks.remove(taskId) == null) {
            return false;
        }
        compactIfNeeded();
        return true;
    }

    /** Pops heap entries that are no longer the live task for their ID. */
    private void discardStaleTop() {
        while (!heap.isEmpty() && !isLive(heap.peek())) {
            heap.poll();
        }
    }

    /** Identity check, not equals(): a re-added task with the same ID is a different object. */
    private boolean isLive(Task task) {
        return tasks.get(task.getTaskId()) == task;
    }

    /**
     * Bounds memory when many tasks are deleted without being extracted.
     * Runs only after at least (live count + slack) deletions, so its
     * O(n log n) cost is amortized to O(log n) per deletion.
     */
    private void compactIfNeeded() {
        if (heap.size() > 2 * tasks.size() + COMPACTION_SLACK) {
            heap.clear();
            heap.addAll(tasks.values());
        }
    }

    /** For tests: the heap's size including stale entries. */
    synchronized int heapSize() {
        return heap.size();
    }
}
