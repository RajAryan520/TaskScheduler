package com.taskscheduler.scheduler.dto;

import com.taskscheduler.common.domain.enums.JobType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateJobRequest(
        @NotBlank(message = "name is required")
        @Size(max = 150, message = "name must be at most 150 characters")
        String name,

        @NotBlank(message = "taskType is required")
        @Size(max = 64, message = "taskType must be at most 64 characters")
        String taskType,

        String payload,

        @NotNull(message = "jobType is required")
        JobType jobType,

        @Size(max = 100, message = "cronExpression must be at most 100 characters")
        String cronExpression,

        Instant scheduledAt,

        @Min(value = 0, message = "maxRetries must be >= 0")
        @Max(value = 10, message = "maxRetries must be <= 10")
        Integer maxRetries
) {
}
