package com.taskscheduler.common.repository;

import com.taskscheduler.common.domain.entity.Job;
import com.taskscheduler.common.domain.enums.JobStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {

    List<Job> findAllByOrderByCreatedAtDesc();

    List<Job> findByStatusOrderByCreatedAtDesc(JobStatus status);

    @Query(value = """
            UPDATE jobs
            SET status = 'DISPATCHED',
                locked_by = :instanceId,
                locked_at = NOW(),
                version = version + 1,
                updated_at = NOW()
            WHERE id IN (
                SELECT id FROM jobs
                WHERE status IN ('SCHEDULED', 'RETRY_WAIT')
                  AND next_run_at <= NOW()
                ORDER BY next_run_at ASC
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            )
            RETURNING *
            """, nativeQuery = true)
    List<Job> claimDueJobs(@Param("instanceId") String instanceId, @Param("batchSize") int batchSize);

    @Modifying
    @Query("""
            UPDATE Job j
            SET j.status = :status,
                j.lockedBy = null,
                j.lockedAt = null,
                j.version = j.version + 1,
                j.updatedAt = CURRENT_TIMESTAMP
            WHERE j.id = :jobId
              AND j.status = com.taskscheduler.common.domain.enums.JobStatus.DISPATCHED
            """)
    int revertDispatchedJob(@Param("jobId") UUID jobId, @Param("status") JobStatus status);
}
