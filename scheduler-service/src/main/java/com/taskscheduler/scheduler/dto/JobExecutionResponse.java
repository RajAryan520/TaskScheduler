package com.taskscheduler.scheduler.dto;

import com.taskscheduler.common.domain.entity.JobExecution;
import com.taskscheduler.common.domain.enums.ExecutionStatus;

import java.time.Instant;
import java.util.UUID;

public record JobExecutionResponse(
        UUID id,
        UUID jobId,
        int attemptNumber,
        String workerId,
        ExecutionStatus status,
        Instant startedAt,
        Instant finishedAt,
        Long durationMs,
        String output,
        String errorMessage
) {
    public static JobExecutionResponse from(JobExecution execution) {
        return new JobExecutionResponse(
                execution.getId(),
                execution.getJobId(),
                execution.getAttemptNumber(),
                execution.getWorkerId(),
                execution.getStatus(),
                execution.getStartedAt(),
                execution.getFinishedAt(),
                execution.getDurationMs(),
                execution.getOutput(),
                execution.getErrorMessage()
        );
    }
}
