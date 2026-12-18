package com.taskscheduler.common.dto;

import com.taskscheduler.common.domain.enums.JobType;

import java.time.Instant;
import java.util.UUID;

public record JobDispatchEvent(
        UUID jobId,
        String name,
        String taskType,
        String payload,
        JobType jobType,
        int attemptNumber,
        Instant dispatchedAt
) {
}
