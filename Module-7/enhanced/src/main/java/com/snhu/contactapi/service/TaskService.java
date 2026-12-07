package com.snhu.contactapi.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.store.ContactStore;
import com.snhu.contactapi.store.TaskStore;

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
 *
 * <h2>Persistence: the database is the source of truth</h2>
 * Tasks are stored in a TaskStore (PostgreSQL in the application). The map
 * and heap above are an in-memory index over the stored rows, kept in step
 * like this:
 * <ul>
 *   <li><b>Startup:</b> once every bean is created, and before the web server
 *       accepts requests, {@link #reloadFromStore()} rebuilds the map and heap
 *       from every stored row.</li>
 *   <li><b>Every change, database first:</b> the store is changed inside a
 *       transaction, and the map and heap are changed only after that
 *       transaction has committed. If the database rejects the change (for
 *       example, a foreign key violation), an exception is thrown before the
 *       heap is touched, so the heap never holds a task the database doesn't
 *       have.</li>
 *   <li><b>The lock covers the whole transaction:</b> each method takes this
 *       service's lock, then runs the transaction with TransactionOperations
 *       (Spring's TransactionTemplate), then updates the heap, then releases
 *       the lock. Annotating a synchronized method with {@code @Transactional}
 *       would not be safe: Spring commits after the method returns, when the
 *       lock is already released, so two threads could commit in a different
 *       order from the one in which they changed the heap.</li>
 *   <li><b>Claiming</b> deletes the task's row in the same step. If the row
 *       is already gone (deleted by something other than this service), that
 *       heap entry is discarded and the next task is tried.</li>
 * </ul>
 * This design assumes a single application instance: each instance has its
 * own heap. Because priorityKey does not depend on the current time, it could
 * instead be stored in an indexed column and claimed with
 * {@code ORDER BY ... LIMIT 1 FOR UPDATE SKIP LOCKED} if the API ever needed
 * to run as several instances.
 */
@Service
public class TaskService implements SmartInitializingSingleton {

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

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final Map<String, Task> tasks = new HashMap<>();
    private final PriorityQueue<Task> heap;

    private final TaskStore store;
    private final ContactStore contacts;
    private final TransactionOperations tx;

    @Autowired
    public TaskService(TaskStore store, ContactStore contacts, TransactionOperations tx) {
        this(store, contacts, tx, URGENCY_ORDER);
    }

    /** For tests: lets the benchmark wrap URGENCY_ORDER to count comparisons. */
    TaskService(TaskStore store, ContactStore contacts, TransactionOperations tx, Comparator<Task> order) {
        this.store = store;
        this.contacts = contacts;
        this.tx = tx;
        this.heap = new PriorityQueue<>(order);
    }

    /**
     * Called by Spring once every singleton bean exists, which is before the
     * embedded web server starts accepting requests. (ApplicationReadyEvent
     * would fire only after the server is already serving, leaving a short
     * window in which the queue looks empty.)
     */
    @Override
    public void afterSingletonsInstantiated() {
        reloadFromStore();
    }

    /**
     * Discards the in-memory map and heap and rebuilds them from every task in
     * the store. Adding n tasks one at a time costs O(n log n). (The
     * PriorityQueue(Collection) constructor can't be used: it ignores the
     * custom comparator unless given another PriorityQueue or a SortedSet.)
     */
    public synchronized void reloadFromStore() {
        List<Task> stored = tx.execute(status -> store.findAll());
        tasks.clear();
        heap.clear();
        if (stored != null) {
            for (Task task : stored) {
                tasks.put(task.getTaskId(), task);
                heap.offer(task);
            }
        }
        log.info("Task queue loaded from storage: {} task(s)", tasks.size());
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

    /**
     * Stores the task, then adds it to the heap once the insert has committed.
     *
     * @return true if added; false if the task is null or its ID already exists
     * @throws IllegalArgumentException if the task names a contact that doesn't exist
     */
    public synchronized boolean addTask(Task task) {
        if (task == null) {
            return false;
        }
        boolean inserted = Boolean.TRUE.equals(tx.execute(status -> {
            String contactId = task.getContactId();
            if (contactId != null && !contacts.existsById(contactId)) {
                throw new IllegalArgumentException("Invalid contact ID: no contact with that ID exists");
            }
            return store.insert(task);
        }));
        if (inserted) {
            tasks.put(task.getTaskId(), task);
            heap.offer(task);
        }
        return inserted;
    }

    /** @return the task, or null if there is no task with that ID */
    public synchronized Task getTask(String taskId) {
        return taskId == null ? null : tasks.get(taskId);
    }

    /** @return the number of tasks currently scheduled */
    public synchronized int size() {
        return tasks.size();
    }

    /**
     * Removes and returns the most urgent task, or null if there are none.
     * The task's row is deleted first; it leaves the heap only once that
     * delete has committed.
     */
    public synchronized Task getNextUrgentTask() {
        while (true) {
            discardStaleTop();
            Task next = heap.peek();
            if (next == null) {
                return null;
            }
            boolean deleted = Boolean.TRUE.equals(tx.execute(status -> store.deleteById(next.getTaskId())));
            heap.poll();
            tasks.remove(next.getTaskId());
            if (deleted) {
                return next;
            }
            // The row was already gone, so this task can't be claimed. Try the next one.
            log.warn("Task '{}' was in the queue but not in storage; skipped", next.getTaskId());
        }
    }

    /** Returns the most urgent task without removing it, or null if there are none. */
    public synchronized Task peekNextUrgentTask() {
        discardStaleTop();
        return heap.peek();
    }

    /**
     * Deletes the task's row, then drops it from the map (its heap entry
     * becomes stale and is discarded lazily).
     *
     * @return true if the task was deleted; false if there was no task with that ID
     */
    public synchronized boolean deleteTask(String taskId) {
        if (taskId == null) {
            return false;
        }
        boolean deleted = Boolean.TRUE.equals(tx.execute(status -> store.deleteById(taskId)));
        if (tasks.remove(taskId) != null) {
            compactIfNeeded();
        }
        return deleted;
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
