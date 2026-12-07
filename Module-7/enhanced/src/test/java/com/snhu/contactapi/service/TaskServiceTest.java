package com.snhu.contactapi.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import com.snhu.contactapi.model.Contact;
import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.store.InMemoryContactStore;
import com.snhu.contactapi.store.InMemoryTaskStore;

/**
 * Tests for TaskService: urgency ordering, aging, lazy deletion, thread
 * safety, and a comparison-count benchmark of the heap against a linear scan.
 *
 * All times are fixed, so every test is deterministic.
 */
public class TaskServiceTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 21, 12, 0);
    private static final Clock CLOCK = Clock.fixed(T0.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private static final long DAY = Duration.ofDays(1).toSeconds();

    private TaskService service;

    /** A TaskService over in-memory stores: these tests check the heap, not the database. */
    private static TaskService newService() {
        return new TaskService(new InMemoryTaskStore(), new InMemoryContactStore(),
                TransactionOperations.withoutTransaction());
    }

    @BeforeEach
    public void setUp() {
        service = newService();
    }

    private static Task task(String id, int priority, LocalDateTime createdAt, LocalDateTime deadline) {
        return new Task(id, null, "Task " + id, "Description of " + id, priority, deadline, createdAt, CLOCK);
    }

    /** Created at T0, due the given number of days later. */
    private static Task task(String id, int priority, int dueInDays) {
        return task(id, priority, T0, T0.plusDays(dueInDays));
    }

    private List<String> drainIds() {
        List<String> ids = new ArrayList<>();
        Task next;
        while ((next = service.getNextUrgentTask()) != null) {
            ids.add(next.getTaskId());
        }
        return ids;
    }

    // ---------- Effective weight ----------

    @Test
    public void testEffectiveWeightAtCreation() {
        // 3 * 1 day + 1 day remaining - 0 waiting = 4 days
        Task t = task("T1", 3, 1);
        assertEquals(4 * DAY, TaskService.calculateEffectiveWeight(t, T0));
    }

    @Test
    public void testEffectiveWeightDecreasesAsTimePasses() {
        // One hour later: 1 hour less remaining and 1 hour more waiting -> 2 hours lower.
        Task t = task("T1", 3, 1);
        assertEquals(4 * DAY - 7_200, TaskService.calculateEffectiveWeight(t, T0.plusHours(1)));
    }

    @Test
    public void testOverdueTaskHasNegativeTimeRemaining() {
        // 1 * 1 day + (-1 day remaining) - (2 days waiting) = -2 days
        Task t = task("T1", 1, 1);
        assertEquals(-2 * DAY, TaskService.calculateEffectiveWeight(t, T0.plusDays(2)));
    }

    @Test
    @DisplayName("Weight equals priorityKey - (1 + A) * now, at any moment")
    public void testWeightDecomposesIntoFixedKeyMinusSharedTerm() {
        Task t = task("T1", 4, T0.minusDays(3), T0.plusDays(10));
        for (LocalDateTime now : List.of(T0.minusYears(1), T0, T0.plusDays(5), T0.plusYears(2))) {
            long nowSeconds = now.toEpochSecond(ZoneOffset.UTC);
            assertEquals(TaskService.priorityKey(t) - (1 + TaskService.AGING_FACTOR) * nowSeconds,
                    TaskService.calculateEffectiveWeight(t, now));
        }
    }

    @Test
    @DisplayName("Heap order matches effective-weight order at every moment")
    public void testHeapOrderMatchesWeightOrderAtAnyTime() {
        Random random = new Random(42);
        List<Task> all = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            Task t = randomTask(random, "R" + i);
            all.add(t);
            service.addTask(t);
        }
        List<String> heapOrder = drainIds();

        // Whatever "now" is, sorting by the current weight gives the same order.
        for (LocalDateTime now : List.of(T0.minusDays(60), T0, T0.plusDays(30), T0.plusDays(365))) {
            List<String> weightOrder = all.stream()
                    .sorted(Comparator.comparingLong((Task t) -> TaskService.calculateEffectiveWeight(t, now))
                            .thenComparing(Task::getCreatedAt)
                            .thenComparing(Task::getTaskId))
                    .map(Task::getTaskId)
                    .toList();
            assertEquals(weightOrder, heapOrder, "Order differs at now = " + now);
        }
    }

    // ---------- Ordering ----------

    @Test
    public void testHigherUrgencyPriorityIsExtractedFirst() {
        service.addTask(task("LOW", 5, 7));
        service.addTask(task("HIGH", 1, 7));
        service.addTask(task("MID", 3, 7));

        assertEquals(List.of("HIGH", "MID", "LOW"), drainIds());
    }

    @Test
    public void testEarlierDeadlineIsExtractedFirstAtSamePriority() {
        service.addTask(task("LATER", 3, 10));
        service.addTask(task("SOONER", 3, 2));

        assertEquals(List.of("SOONER", "LATER"), drainIds());
    }

    @Test
    public void testCloseDeadlineCanOutrankBetterPriority() {
        // Priority 4 due in 1 day (weight 5 days) beats priority 2 due in 10 days (weight 12 days).
        service.addTask(task("P2_FAR", 2, 10));
        service.addTask(task("P4_SOON", 4, 1));

        assertEquals(List.of("P4_SOON", "P2_FAR"), drainIds());
    }

    @Test
    public void testOverdueTaskOutranksTaskDueInFuture() {
        service.addTask(task("FUTURE", 3, T0.minusDays(1), T0.plusDays(5)));
        service.addTask(task("OVERDUE", 3, T0.minusDays(10), T0.minusDays(2)));

        assertEquals(List.of("OVERDUE", "FUTURE"), drainIds());
    }

    @Test
    public void testEqualKeysAreBrokenByEarlierCreatedAt() {
        // Same key: (created T0, due T0+10d) vs (created T0+1d, due T0+9d).
        Task first = task("B_FIRST", 3, T0, T0.plusDays(10));
        Task second = task("A_SECOND", 3, T0.plusDays(1), T0.plusDays(9));
        assertEquals(TaskService.priorityKey(first), TaskService.priorityKey(second));

        service.addTask(second);
        service.addTask(first);
        assertEquals(List.of("B_FIRST", "A_SECOND"), drainIds());
    }

    @Test
    public void testIdenticalTimingIsBrokenByTaskId() {
        service.addTask(task("T2", 3, 5));
        service.addTask(task("T1", 3, 5));

        assertEquals(List.of("T1", "T2"), drainIds());
    }

    // ---------- Aging / anti-starvation ----------
    //
    // A priority-5 task waits while priority-1 tasks keep arriving, each due
    // 30 days after it is created. With P = 1 day and A = 1, a newcomer created
    // X days after the old task has key  2*T0 + 2X + 31 days, versus the old
    // task's  2*T0 + 35 days. The old task therefore wins once X exceeds 2 days.

    @Test
    @DisplayName("Aging: new priority-1 task created 1 day later still wins")
    public void testNewHighPriorityTaskWinsBeforeAgingThreshold() {
        service.addTask(task("OLD_LOW", 5, T0, T0.plusDays(30)));
        service.addTask(task("NEW_HIGH", 1, T0.plusDays(1), T0.plusDays(31)));

        assertEquals("NEW_HIGH", service.peekNextUrgentTask().getTaskId());
    }

    @Test
    @DisplayName("Aging: at exactly 2 days the keys tie and the older task wins")
    public void testAgingThresholdTieGoesToOlderTask() {
        Task oldLow = task("OLD_LOW", 5, T0, T0.plusDays(30));
        Task newHigh = task("NEW_HIGH", 1, T0.plusDays(2), T0.plusDays(32));
        assertEquals(TaskService.priorityKey(oldLow), TaskService.priorityKey(newHigh));

        service.addTask(oldLow);
        service.addTask(newHigh);
        assertEquals("OLD_LOW", service.peekNextUrgentTask().getTaskId());
    }

    @Test
    @DisplayName("Aging: a priority-5 task that waited 3 days beats a brand-new priority-1 task")
    public void testLongWaitingLowPriorityTaskIsNotStarved() {
        service.addTask(task("OLD_LOW", 5, T0, T0.plusDays(30)));
        service.addTask(task("NEW_HIGH", 1, T0.plusDays(3), T0.plusDays(33)));

        assertEquals("OLD_LOW", service.peekNextUrgentTask().getTaskId());
    }

    @Test
    @DisplayName("Aging: a steady stream of new priority-1 tasks can't starve an old priority-5 task")
    public void testStreamOfNewTasksCannotStarveOldTask() {
        service.addTask(task("OLD_LOW", 5, T0, T0.plusDays(30)));
        // One new priority-1 task every 6 hours for 10 days.
        for (int i = 1; i <= 40; i++) {
            LocalDateTime created = T0.plusHours(6L * i);
            service.addTask(task("NEW" + i, 1, created, created.plusDays(30)));
        }
        List<String> order = drainIds();

        // Only newcomers created less than 2 days after OLD_LOW (6h..42h: 7 tasks) outrank it.
        assertEquals(7, order.indexOf("OLD_LOW"));
    }

    // ---------- Peek / extract / empty ----------

    @Test
    public void testPeekDoesNotRemove() {
        service.addTask(task("T1", 1, 1));

        assertEquals("T1", service.peekNextUrgentTask().getTaskId());
        assertEquals("T1", service.peekNextUrgentTask().getTaskId());
        assertEquals(1, service.size());
        assertNotNull(service.getTask("T1"));
    }

    @Test
    public void testExtractRemovesFromHeapAndMap() {
        service.addTask(task("T1", 1, 1));

        assertEquals("T1", service.getNextUrgentTask().getTaskId());
        assertNull(service.getTask("T1"));
        assertEquals(0, service.size());
        assertNull(service.getNextUrgentTask());
    }

    @Test
    public void testEmptyServiceReturnsNull() {
        assertNull(service.peekNextUrgentTask());
        assertNull(service.getNextUrgentTask());
        assertEquals(0, service.size());
    }

    // ---------- Add / get ----------

    @Test
    public void testAddAndGetTask() {
        Task t = task("T1", 2, 3);
        assertTrue(service.addTask(t));
        assertSame(t, service.getTask("T1"));
        assertEquals(1, service.size());
    }

    @Test
    public void testDuplicateIdIsRejected() {
        assertTrue(service.addTask(task("T1", 2, 3)));
        assertFalse(service.addTask(task("T1", 1, 1)));
        assertEquals(1, service.size());
        assertEquals(2, service.getTask("T1").getBasePriority());   // original kept
    }

    @Test
    public void testNullTaskAndNullIdAreHandled() {
        assertFalse(service.addTask(null));
        assertNull(service.getTask(null));
        assertFalse(service.deleteTask(null));
    }

    @Test
    public void testGetMissingTaskReturnsNull() {
        assertNull(service.getTask("NOPE"));
    }

    // ---------- Persistence: the store is the source of truth ----------

    @Test
    public void testTaskLinkedToMissingContactIsRejected() {
        Task linked = new Task("T1", "NOPE", "Task", "Description", 3, T0.plusDays(1), T0, CLOCK);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> service.addTask(linked));
        assertEquals("Invalid contact ID: no contact with that ID exists", ex.getMessage());
        assertEquals(0, service.size());
        assertNull(service.peekNextUrgentTask(), "A rejected task must never reach the heap");
    }

    @Test
    public void testTaskLinkedToExistingContactIsAccepted() {
        InMemoryContactStore contacts = new InMemoryContactStore();
        contacts.insert(new Contact("C1", "Jane", "Smith", "9876543210", "456 Oak Ave"));
        TaskService linkedService = new TaskService(new InMemoryTaskStore(), contacts,
                TransactionOperations.withoutTransaction());

        assertTrue(linkedService.addTask(new Task("T1", "C1", "Task", "Description", 3, T0.plusDays(1), T0, CLOCK)));
        assertEquals("C1", linkedService.getTask("T1").getContactId());
    }

    @Test
    public void testAddDeleteAndClaimAreWrittenToTheStore() {
        InMemoryTaskStore store = new InMemoryTaskStore();
        TaskService stored = new TaskService(store, new InMemoryContactStore(),
                TransactionOperations.withoutTransaction());

        stored.addTask(task("A", 1, 1));
        stored.addTask(task("B", 2, 2));
        stored.addTask(task("C", 3, 3));
        assertEquals(3, store.findAll().size());

        assertTrue(stored.deleteTask("B"));
        assertEquals("A", stored.getNextUrgentTask().getTaskId());
        assertEquals(List.of("C"), store.findAll().stream().map(Task::getTaskId).toList());
    }

    @Test
    @DisplayName("Restart: a new service rebuilds the same heap order from the store")
    public void testReloadFromStoreRestoresTheSameOrder() {
        InMemoryTaskStore store = new InMemoryTaskStore();
        TaskService before = new TaskService(store, new InMemoryContactStore(),
                TransactionOperations.withoutTransaction());
        before.addTask(task("LOW", 5, 30));
        before.addTask(task("HIGH", 1, 1));
        before.addTask(task("MID", 3, 7));
        before.addTask(task("OLD", 4, T0.minusDays(20), T0.plusDays(10)));   // aged: very urgent
        before.deleteTask("MID");

        // "Restart": a new service instance over the same store. Its heap starts empty.
        TaskService after = new TaskService(store, new InMemoryContactStore(),
                TransactionOperations.withoutTransaction());
        assertEquals(0, after.size());
        after.reloadFromStore();

        assertEquals(3, after.size());
        assertNull(after.getTask("MID"), "A deleted task must stay deleted after a restart");
        List<String> order = new ArrayList<>();
        Task next;
        while ((next = after.getNextUrgentTask()) != null) {
            order.add(next.getTaskId());
        }
        assertEquals(List.of("OLD", "HIGH", "LOW"), order);
        assertTrue(store.findAll().isEmpty(), "Claiming must delete the stored rows");
    }

    @Test
    @DisplayName("Claim skips a task whose row was already deleted outside this service")
    public void testClaimSkipsTaskMissingFromStore() {
        InMemoryTaskStore store = new InMemoryTaskStore();
        TaskService stored = new TaskService(store, new InMemoryContactStore(),
                TransactionOperations.withoutTransaction());
        stored.addTask(task("FIRST", 1, 1));
        stored.addTask(task("SECOND", 2, 2));

        store.deleteById("FIRST");   // e.g. removed by another process

        assertEquals("SECOND", stored.getNextUrgentTask().getTaskId());
        assertNull(stored.getNextUrgentTask());
        assertEquals(0, stored.size());
    }

    // ---------- Delete (lazy deletion) ----------

    @Test
    public void testDeletedTaskIsNeverExtracted() {
        service.addTask(task("URGENT", 1, 1));
        service.addTask(task("LATER", 5, 30));

        assertTrue(service.deleteTask("URGENT"));
        assertNull(service.getTask("URGENT"));
        assertEquals(1, service.size());
        assertEquals("LATER", service.peekNextUrgentTask().getTaskId());
        assertEquals(List.of("LATER"), drainIds());
    }

    @Test
    public void testDeleteMissingTaskReturnsFalse() {
        assertFalse(service.deleteTask("NOPE"));
        service.addTask(task("T1", 1, 1));
        assertTrue(service.deleteTask("T1"));
        assertFalse(service.deleteTask("T1"));   // already deleted
    }

    @Test
    @DisplayName("Lazy deletion: a deleted task can't come back when its ID is reused")
    public void testReusedIdDoesNotResurrectDeletedTask() {
        service.addTask(task("T1", 1, 1));          // very urgent; its heap entry stays after delete
        service.deleteTask("T1");
        service.addTask(task("T1", 5, 30));         // same ID, not urgent
        service.addTask(task("T2", 3, 7));

        // The stale urgent T1 must be skipped: T2 comes first, then the new T1.
        assertEquals(List.of("T2", "T1"), drainIds());
    }

    @Test
    @DisplayName("Lazy deletion: heap is compacted so stale entries can't pile up")
    public void testHeapIsCompactedAfterManyDeletions() {
        for (int i = 0; i < 1_000; i++) {
            service.addTask(task("T" + i, 1 + i % 5, 1 + i % 30));
        }
        for (int i = 0; i < 1_000; i++) {
            service.deleteTask("T" + i);
        }
        assertEquals(0, service.size());
        assertTrue(service.heapSize() <= 32, "Heap still holds " + service.heapSize() + " entries");
        assertNull(service.getNextUrgentTask());
    }

    @Test
    public void testOrderIsCorrectAfterCompaction() {
        for (int i = 0; i < 100; i++) {
            service.addTask(task(String.format("T%03d", i), 3, 1 + i));   // later index = later deadline
        }
        for (int i = 0; i < 100; i += 2) {
            service.deleteTask(String.format("T%03d", i));                  // delete the even ones
        }
        List<String> expected = new ArrayList<>();
        for (int i = 1; i < 100; i += 2) {
            expected.add(String.format("T%03d", i));
        }
        assertEquals(expected, drainIds());
    }

    // ---------- Thread safety ----------

    @Test
    public void testConcurrentAddsOfDistinctIdsAreAllKept() throws Exception {
        int threads = 8;
        int perThread = 500;
        runConcurrently(threads, t -> {
            for (int i = 0; i < perThread; i++) {
                service.addTask(task("T" + t + "_" + i, 1 + i % 5, 1 + i % 30));
            }
            return null;
        });

        assertEquals(threads * perThread, service.size());
        assertEquals(threads * perThread, drainIds().size());
    }

    @Test
    public void testConcurrentAddsOfSameIdAllowExactlyOne() throws Exception {
        List<Boolean> results = runConcurrently(16, t -> service.addTask(task("DUP", 1 + t % 5, 1)));

        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, service.size());
    }

    @FunctionalInterface
    private interface ThreadBody<T> {
        T run(int threadIndex) throws Exception;
    }

    /** Starts all threads at the same moment and returns each thread's result. */
    private static <T> List<T> runConcurrently(int threads, ThreadBody<T> body) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                int index = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    return body.run(index);
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------- Benchmark: heap vs. linear scan ----------

    /**
     * Drains 10,000 tasks in urgency order two ways and counts comparisons:
     *   - min-heap (TaskService):  O(n log n) in total
     *   - linear scan of a list:   O(n^2) in total (n + (n-1) + ... + 1 comparisons)
     * Comparison counts are deterministic, so they are asserted. Wall-clock
     * times vary with the machine, JIT and GC, so they are printed only.
     */
    @Test
    @DisplayName("Benchmark: heap vs. linear scan, 10,000 tasks")
    public void testHeapUsesFarFewerComparisonsThanLinearScan() {
        int n = 10_000;
        Random random = new Random(42);
        List<Task> tasks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            tasks.add(randomTask(random, "B" + i));
        }

        // Heap: insert all, then extract all.
        AtomicLong heapComparisons = new AtomicLong();
        TaskService heapService = new TaskService(new InMemoryTaskStore(), new InMemoryContactStore(),
                TransactionOperations.withoutTransaction(), counting(heapComparisons));
        long heapStart = System.nanoTime();
        tasks.forEach(heapService::addTask);
        long insertComparisons = heapComparisons.get();
        List<String> heapOrder = new ArrayList<>(n);
        Task next;
        while ((next = heapService.getNextUrgentTask()) != null) {
            heapOrder.add(next.getTaskId());
        }
        long heapNanos = System.nanoTime() - heapStart;
        long extractComparisons = heapComparisons.get() - insertComparisons;

        // Linear scan: find the minimum of the remaining tasks, n times.
        AtomicLong scanComparisons = new AtomicLong();
        Comparator<Task> scanOrder = counting(scanComparisons);
        List<Task> remaining = new ArrayList<>(tasks);
        long scanStart = System.nanoTime();
        List<String> scanOrderIds = new ArrayList<>(n);
        while (!remaining.isEmpty()) {
            int best = 0;
            for (int i = 1; i < remaining.size(); i++) {
                if (scanOrder.compare(remaining.get(i), remaining.get(best)) < 0) {
                    best = i;
                }
            }
            scanOrderIds.add(remaining.get(best).getTaskId());
            // O(1) removal: move the last element into the gap.
            remaining.set(best, remaining.get(remaining.size() - 1));
            remaining.remove(remaining.size() - 1);
        }
        long scanNanos = System.nanoTime() - scanStart;

        // Both must produce exactly the same order.
        assertEquals(scanOrderIds, heapOrder);

        // Linear scan: exactly n(n-1)/2 comparisons.
        long expectedScan = (long) n * (n - 1) / 2;
        assertEquals(expectedScan, scanComparisons.get());

        // Heap: each insert and each extract is O(log n). Bound: 2 * n * log2(n) for each phase.
        long log2n = 64 - Long.numberOfLeadingZeros(n);   // ceil-ish log2(10,000) = 14
        assertTrue(insertComparisons <= 2 * n * log2n, "insert comparisons: " + insertComparisons);
        assertTrue(extractComparisons <= 2 * n * log2n, "extract comparisons: " + extractComparisons);
        assertTrue(heapComparisons.get() * 100 < scanComparisons.get(),
                "Heap should need over 100x fewer comparisons than a linear scan");

        System.out.printf("%n=== Benchmark: drain %,d tasks in urgency order ===%n", n);
        System.out.printf("Min-heap     : %,12d comparisons (%,d insert + %,d extract)  %,8.1f ms%n",
                heapComparisons.get(), insertComparisons, extractComparisons, heapNanos / 1e6);
        System.out.printf("Linear scan  : %,12d comparisons                              %,8.1f ms%n",
                scanComparisons.get(), scanNanos / 1e6);
        System.out.printf("Ratio        : %,.0fx fewer comparisons with the heap%n%n",
                (double) scanComparisons.get() / heapComparisons.get());
    }

    private static Comparator<Task> counting(AtomicLong counter) {
        return (a, b) -> {
            counter.incrementAndGet();
            return TaskService.URGENCY_ORDER.compare(a, b);
        };
    }

    /** Priority 1-5, created up to 30 days before T0, due 1 hour to 60 days after creation. */
    private static Task randomTask(Random random, String id) {
        LocalDateTime created = T0.minusSeconds(random.nextInt((int) (30 * DAY)));
        LocalDateTime deadline = created.plusSeconds(3_600 + random.nextInt((int) (60 * DAY)));
        return task(id, 1 + random.nextInt(5), created, deadline);
    }
}
