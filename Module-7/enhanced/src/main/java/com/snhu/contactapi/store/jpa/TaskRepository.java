package com.snhu.contactapi.store.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data repository for tasks. As in ContactRepository, every value is
 * sent as a bound parameter, never concatenated into SQL.
 */
interface TaskRepository extends JpaRepository<TaskEntity, String> {

    /** Derived query: SELECT count(*) FROM tasks WHERE contact_id = ? (uses idx_tasks_contact_id). */
    long countByContactId(String contactId);

    /** Single-statement delete that reports whether the row existed. */
    @Modifying
    @Query("delete from TaskEntity t where t.taskId = :id")
    int deleteByIdReturningCount(@Param("id") String id);
}
