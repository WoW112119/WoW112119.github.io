package com.snhu.contactapi.store;

import java.util.List;

import com.snhu.contactapi.model.Task;

/**
 * Where tasks are kept: the durable source of truth behind TaskService's
 * in-memory min-heap. The heap orders tasks; this store makes them survive a
 * restart. See TaskService for how the two are kept in step.
 *
 * Implementations are called inside a transaction opened by the service.
 */
public interface TaskStore {

    /** @return true if inserted; false if a task with that ID already exists */
    boolean insert(Task task);

    /** @return true if a task was deleted; false if no task had that ID */
    boolean deleteById(String taskId);

    /** Every stored task, in no particular order. Used to rebuild the heap on startup. */
    List<Task> findAll();

    /** @return how many tasks are linked to the contact (for the delete-contact check) */
    long countByContactId(String contactId);
}
