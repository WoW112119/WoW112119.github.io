package com.snhu.contactapi.store.jpa;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.snhu.contactapi.model.Task;
import com.snhu.contactapi.store.TaskStore;

/**
 * PostgreSQL-backed TaskStore. Each method is meant to run inside the
 * transaction that TaskService opens; the repository calls join it.
 */
@Repository
public class JpaTaskStore implements TaskStore {

    private final TaskRepository repository;

    JpaTaskStore(TaskRepository repository) {
        this.repository = repository;
    }

    /** Same duplicate handling as JpaContactStore.insert. */
    @Override
    public boolean insert(Task task) {
        if (repository.existsById(task.getTaskId())) {
            return false;
        }
        repository.saveAndFlush(TaskMapper.toEntity(task));
        return true;
    }

    @Override
    public boolean deleteById(String taskId) {
        return repository.deleteByIdReturningCount(taskId) > 0;
    }

    @Override
    public List<Task> findAll() {
        return repository.findAll().stream().map(TaskMapper::toDomain).toList();
    }

    @Override
    public long countByContactId(String contactId) {
        return repository.countByContactId(contactId);
    }
}
