package com.snhu.contactapi.store;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import com.snhu.contactapi.model.Task;

/**
 * Test-only TaskStore backed by a ConcurrentHashMap. Two TaskService
 * instances sharing one store simulate an application restart: the second
 * service rebuilds its heap from what the first one stored.
 */
public class InMemoryTaskStore implements TaskStore {

    private final Map<String, Task> tasks = new ConcurrentHashMap<>();

    @Override
    public boolean insert(Task task) {
        return tasks.putIfAbsent(task.getTaskId(), task) == null;
    }

    @Override
    public boolean deleteById(String taskId) {
        return tasks.remove(taskId) != null;
    }

    @Override
    public List<Task> findAll() {
        return List.copyOf(tasks.values());
    }

    @Override
    public long countByContactId(String contactId) {
        return tasks.values().stream()
                .filter(task -> Objects.equals(task.getContactId(), contactId))
                .count();
    }
}
