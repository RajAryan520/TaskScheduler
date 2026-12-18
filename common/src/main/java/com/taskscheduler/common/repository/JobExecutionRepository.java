package com.taskscheduler.common.repository;

import com.taskscheduler.common.domain.entity.JobExecution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface JobExecutionRepository extends JpaRepository<JobExecution, UUID> {

    List<JobExecution> findByJobIdOrderByAttemptNumberDescStartedAtDesc(UUID jobId);
}
