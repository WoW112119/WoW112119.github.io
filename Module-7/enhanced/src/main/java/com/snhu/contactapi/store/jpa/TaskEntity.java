package com.snhu.contactapi.store.jpa;

import java.time.LocalDateTime;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A row of the tasks table.
 *
 * Task itself is immutable, and must stay that way: the min-heap in
 * TaskService would silently return tasks in the wrong order if a task's
 * priority or deadline could change while it sits in the heap. JPA needs
 * mutable fields and a no-argument constructor, so it gets this separate class
 * instead, and TaskMapper converts between the two.
 *
 * contact_id is mapped as a plain column holding the contact's ID, not as a
 * {@code @ManyToOne Contact}. The foreign key is enforced by the database
 * (fk_tasks_contact); loading a task never needs to load its contact.
 *
 * Rows are only inserted and deleted, never updated (all columns are
 * updatable = false). See ContactEntity for why this implements Persistable.
 */
@Entity
@Table(name = "tasks")
public class TaskEntity implements Persistable<String> {

    @Id
    @Column(name = "task_id", length = 10, nullable = false, updatable = false)
    private String taskId;

    @Column(name = "contact_id", length = 10, updatable = false)
    private String contactId;

    @Column(name = "name", length = 20, nullable = false, updatable = false)
    private String name;

    @Column(name = "description", length = 50, nullable = false, updatable = false)
    private String description;

    @Column(name = "base_priority", nullable = false, updatable = false)
    private int basePriority;

    @Column(name = "deadline", nullable = false, updatable = false)
    private LocalDateTime deadline;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Transient
    private boolean isNew = true;

    /** Required by JPA. */
    protected TaskEntity() {
    }

    TaskEntity(String taskId, String contactId, String name, String description,
               int basePriority, LocalDateTime deadline, LocalDateTime createdAt) {
        this.taskId = taskId;
        this.contactId = contactId;
        this.name = name;
        this.description = description;
        this.basePriority = basePriority;
        this.deadline = deadline;
        this.createdAt = createdAt;
    }

    @Override
    public String getId() {
        return taskId;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.isNew = false;
    }

    String getTaskId() {
        return taskId;
    }

    String getContactId() {
        return contactId;
    }

    String getName() {
        return name;
    }

    String getDescription() {
        return description;
    }

    int getBasePriority() {
        return basePriority;
    }

    LocalDateTime getDeadline() {
        return deadline;
    }

    LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
