package com.taskscheduler.scheduler.dto;

import com.taskscheduler.common.domain.entity.Job;
import com.taskscheduler.common.domain.enums.JobStatus;
import com.taskscheduler.common.domain.enums.JobType;

import java.time.Instant;
import java.util.UUID;

public record JobResponse(
        UUID id,
        String name,
        String taskType,
        String payload,
        JobType jobType,
        String cronExpression,
        JobStatus status,
        Instant nextRunAt,
        int retryCount,
        int maxRetries,
        String lockedBy,
        Instant lockedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static JobResponse from(Job job) {
        return new JobResponse(
                job.getId(),
                job.getName(),
                job.getTaskType(),
                job.getPayload(),
                job.getJobType(),
                job.getCronExpression(),
                job.getStatus(),
                job.getNextRunAt(),
                job.getRetryCount(),
                job.getMaxRetries(),
                job.getLockedBy(),
                job.getLockedAt(),
                job.getCreatedAt(),
                job.getUpdatedAt()
        );
    }
}
