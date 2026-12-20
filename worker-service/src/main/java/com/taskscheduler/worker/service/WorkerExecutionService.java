package com.taskscheduler.worker.service;

import com.taskscheduler.common.domain.entity.Job;
import com.taskscheduler.common.domain.entity.JobExecution;
import com.taskscheduler.common.domain.enums.ExecutionStatus;
import com.taskscheduler.common.domain.enums.JobStatus;
import com.taskscheduler.common.domain.enums.JobType;
import com.taskscheduler.common.dto.JobDispatchEvent;
import com.taskscheduler.common.repository.JobExecutionRepository;
import com.taskscheduler.common.repository.JobRepository;
import com.taskscheduler.worker.handler.TaskHandler;
import com.taskscheduler.worker.handler.TaskHandlerRegistry;
import com.taskscheduler.worker.handler.UnsupportedTaskTypeException;
import com.taskscheduler.worker.kafka.DlqPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;

@Slf4j
@Service
public class WorkerExecutionService {

    private final JobRepository jobRepository;
    private final JobExecutionRepository jobExecutionRepository;
    private final TaskHandlerRegistry taskHandlerRegistry;
    private final DlqPublisher dlqPublisher;
    private final TransactionTemplate transactionTemplate;
    private final String workerId;
    private final long baseDelaySeconds;

    public WorkerExecutionService(
            JobRepository jobRepository,
            JobExecutionRepository jobExecutionRepository,
            TaskHandlerRegistry taskHandlerRegistry,
            DlqPublisher dlqPublisher,
            TransactionTemplate transactionTemplate,
            @Value("${worker.id:worker-1}") String workerId,
            @Value("${worker.retry.base-delay-seconds:2}") long baseDelaySeconds
    ) {
        this.jobRepository = jobRepository;
        this.jobExecutionRepository = jobExecutionRepository;
        this.taskHandlerRegistry = taskHandlerRegistry;
        this.dlqPublisher = dlqPublisher;
        this.transactionTemplate = transactionTemplate;
        this.workerId = workerId;
        this.baseDelaySeconds = baseDelaySeconds;
    }

    public void execute(JobDispatchEvent event) {
        Instant startedAt = Instant.now();
        UUID executionId = transactionTemplate.execute(status -> startExecution(event, startedAt));
        if (executionId == null) {
            return;
        }

        try {
            TaskHandler handler = taskHandlerRegistry.getHandler(event.taskType());
            String output = handler.execute(event);

            Instant finishedAt = Instant.now();
            long durationMs = Duration.between(startedAt, finishedAt).toMillis();
            transactionTemplate.executeWithoutResult(
                    status -> completeSuccess(event.jobId(), executionId, finishedAt, durationMs, output)
            );
        } catch (Exception ex) {
            Instant finishedAt = Instant.now();
            long durationMs = Duration.between(startedAt, finishedAt).toMillis();
            boolean sendToDlq = Boolean.TRUE.equals(transactionTemplate.execute(
                    status -> completeFailure(event, executionId, finishedAt, durationMs, ex)
            ));
            if (sendToDlq) {
                dlqPublisher.publish(event, ex.getMessage());
            }
        }
    }

    private UUID startExecution(JobDispatchEvent event, Instant startedAt) {
        Job job = jobRepository.findById(event.jobId()).orElse(null);
        if (job == null) {
            log.warn("Ignoring event for missing jobId={}", event.jobId());
            return null;
        }
        if (job.getStatus() != JobStatus.DISPATCHED) {
            log.info("Skipping jobId={} because current status is {} (expected DISPATCHED)",
                    job.getId(), job.getStatus());
            return null;
        }

        job.setStatus(JobStatus.RUNNING);
        jobRepository.save(job);

        JobExecution execution = new JobExecution();
        execution.setJobId(job.getId());
        execution.setAttemptNumber(event.attemptNumber());
        execution.setWorkerId(workerId);
        execution.setStatus(ExecutionStatus.RUNNING);
        execution.setStartedAt(startedAt);

        JobExecution savedExecution = jobExecutionRepository.save(execution);
        return savedExecution.getId();
    }

    private void completeSuccess(UUID jobId, UUID executionId, Instant finishedAt, long durationMs, String output) {
        JobExecution execution = jobExecutionRepository.findById(executionId).orElseThrow();
        execution.setStatus(ExecutionStatus.SUCCESS);
        execution.setFinishedAt(finishedAt);
        execution.setDurationMs(durationMs);
        execution.setOutput(output);
        jobExecutionRepository.save(execution);

        Job job = jobRepository.findById(jobId).orElseThrow();
        job.setLockedBy(null);
        job.setLockedAt(null);

        if (job.getJobType() == JobType.CRON) {
            job.setRetryCount(0);
            job.setNextRunAt(computeNextCronRun(job.getCronExpression(), finishedAt));
            job.setStatus(JobStatus.SCHEDULED);
            log.info("Completed CRON jobId={} in {}ms; nextRunAt={}", jobId, durationMs, job.getNextRunAt());
        } else {
            job.setStatus(JobStatus.COMPLETED);
            log.info("Completed ONE_TIME jobId={} in {}ms", jobId, durationMs);
        }
        jobRepository.save(job);
    }

    private boolean completeFailure(
            JobDispatchEvent event,
            UUID executionId,
            Instant finishedAt,
            long durationMs,
            Exception error
    ) {
        JobExecution execution = jobExecutionRepository.findById(executionId).orElseThrow();
        execution.setStatus(ExecutionStatus.FAILED);
        execution.setFinishedAt(finishedAt);
        execution.setDurationMs(durationMs);
        execution.setErrorMessage(error.getMessage());
        jobExecutionRepository.save(execution);

        Job job = jobRepository.findById(event.jobId()).orElseThrow();
        job.setLockedBy(null);
        job.setLockedAt(null);

        boolean nonRetryable = error instanceof UnsupportedTaskTypeException;
        if (!nonRetryable && job.getRetryCount() < job.getMaxRetries()) {
            long delaySeconds = baseDelaySeconds * (1L << job.getRetryCount());
            job.setRetryCount(job.getRetryCount() + 1);
            job.setStatus(JobStatus.RETRY_WAIT);
            job.setNextRunAt(finishedAt.plusSeconds(delaySeconds));
            jobRepository.save(job);
            log.warn("Job jobId={} failed on attempt {}; scheduled retry #{} in {}s (nextRunAt={}): {}",
                    job.getId(), event.attemptNumber(), job.getRetryCount(), delaySeconds, job.getNextRunAt(),
                    error.getMessage());
            return false;
        }

        if (!nonRetryable && job.getJobType() == JobType.CRON) {
            job.setRetryCount(0);
            job.setNextRunAt(computeNextCronRun(job.getCronExpression(), finishedAt));
            job.setStatus(JobStatus.SCHEDULED);
            jobRepository.save(job);
            log.error("CRON jobId={} exhausted retries on attempt {}; sending to DLQ and rescheduling next tick {}",
                    job.getId(), event.attemptNumber(), job.getNextRunAt());
            return true;
        }

        job.setStatus(JobStatus.FAILED);
        jobRepository.save(job);
        log.error("Job jobId={} permanently FAILED on attempt {}; sending to DLQ: {}",
                job.getId(), event.attemptNumber(), error.getMessage());
        return true;
    }

    private Instant computeNextCronRun(String cronExpression, Instant from) {
        CronExpression parsed = CronExpression.parse(cronExpression.trim());
        ZonedDateTime next = parsed.next(from.atZone(ZoneOffset.UTC));
        if (next == null) {
            throw new IllegalStateException("Cron expression has no future execution time: " + cronExpression);
        }
        return next.toInstant();
    }
}
