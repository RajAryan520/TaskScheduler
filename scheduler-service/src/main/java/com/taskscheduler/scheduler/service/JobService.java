package com.taskscheduler.scheduler.service;

import com.taskscheduler.common.domain.entity.Job;
import com.taskscheduler.common.domain.enums.JobStatus;
import com.taskscheduler.common.domain.enums.JobType;
import com.taskscheduler.common.repository.JobExecutionRepository;
import com.taskscheduler.common.repository.JobRepository;
import com.taskscheduler.scheduler.dto.CreateJobRequest;
import com.taskscheduler.scheduler.dto.JobExecutionResponse;
import com.taskscheduler.scheduler.dto.JobResponse;
import com.taskscheduler.scheduler.exception.InvalidJobStateException;
import com.taskscheduler.scheduler.exception.JobNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class JobService {

    private final JobRepository jobRepository;
    private final JobExecutionRepository jobExecutionRepository;
    private final CronService cronService;
    private final int defaultMaxRetries;
    private final Set<String> allowedTaskTypes;

    public JobService(
            JobRepository jobRepository,
            JobExecutionRepository jobExecutionRepository,
            CronService cronService,
            @Value("${scheduler.default-max-retries:3}") int defaultMaxRetries,
            @Value("${scheduler.allowed-task-types:LOG_TASK,HTTP_WEBHOOK,SIMULATED_FAIL}") Set<String> allowedTaskTypes
    ) {
        this.jobRepository = jobRepository;
        this.jobExecutionRepository = jobExecutionRepository;
        this.cronService = cronService;
        this.defaultMaxRetries = defaultMaxRetries;
        this.allowedTaskTypes = allowedTaskTypes;
    }

    @Transactional
    public JobResponse createJob(CreateJobRequest request) {
        String normalizedTaskType = request.taskType().trim().toUpperCase();
        if (!allowedTaskTypes.isEmpty() && !allowedTaskTypes.contains(normalizedTaskType)) {
            throw new IllegalArgumentException(
                    "Unsupported taskType '" + request.taskType() + "'. Allowed: " + allowedTaskTypes
            );
        }

        Instant now = Instant.now();
        Instant nextRunAt;
        String cronExpression = null;

        if (request.jobType() == JobType.CRON) {
            cronService.validate(request.cronExpression());
            cronExpression = request.cronExpression().trim();
            nextRunAt = cronService.computeNextRun(cronExpression, now);
        } else {
            nextRunAt = request.scheduledAt() != null ? request.scheduledAt() : now;
        }

        Job job = new Job();
        job.setName(request.name().trim());
        job.setTaskType(normalizedTaskType);
        job.setPayload(request.payload() != null ? request.payload() : "{}");
        job.setJobType(request.jobType());
        job.setCronExpression(cronExpression);
        job.setStatus(JobStatus.SCHEDULED);
        job.setNextRunAt(nextRunAt);
        job.setRetryCount(0);
        job.setMaxRetries(request.maxRetries() != null ? request.maxRetries() : defaultMaxRetries);

        Job saved = jobRepository.save(job);
        return JobResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<JobResponse> getJobs(JobStatus status) {
        List<Job> jobs = (status != null)
                ? jobRepository.findByStatusOrderByCreatedAtDesc(status)
                : jobRepository.findAllByOrderByCreatedAtDesc();
        return jobs.stream().map(JobResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public JobResponse getJob(UUID id) {
        return JobResponse.from(findJobOrThrow(id));
    }

    @Transactional
    public JobResponse pauseJob(UUID id) {
        Job job = findJobOrThrow(id);
        if (job.getStatus() != JobStatus.SCHEDULED && job.getStatus() != JobStatus.RETRY_WAIT) {
            throw new InvalidJobStateException(
                    "Cannot pause job in status " + job.getStatus() + ". Only SCHEDULED or RETRY_WAIT jobs can be paused."
            );
        }
        job.setStatus(JobStatus.PAUSED);
        return JobResponse.from(jobRepository.save(job));
    }

    @Transactional
    public JobResponse resumeJob(UUID id) {
        Job job = findJobOrThrow(id);
        if (job.getStatus() != JobStatus.PAUSED) {
            throw new InvalidJobStateException(
                    "Cannot resume job in status " + job.getStatus() + ". Only PAUSED jobs can be resumed."
            );
        }
        Instant now = Instant.now();
        if (job.getJobType() == JobType.CRON) {
            job.setNextRunAt(cronService.computeNextRun(job.getCronExpression(), now));
        } else if (job.getNextRunAt().isBefore(now)) {
            job.setNextRunAt(now);
        }
        job.setStatus(JobStatus.SCHEDULED);
        return JobResponse.from(jobRepository.save(job));
    }

    @Transactional
    public JobResponse cancelJob(UUID id) {
        Job job = findJobOrThrow(id);
        if (job.getStatus() == JobStatus.COMPLETED
                || job.getStatus() == JobStatus.FAILED
                || job.getStatus() == JobStatus.CANCELLED) {
            throw new InvalidJobStateException("Job is already in terminal status: " + job.getStatus());
        }
        job.setStatus(JobStatus.CANCELLED);
        return JobResponse.from(jobRepository.save(job));
    }

    @Transactional(readOnly = true)
    public List<JobExecutionResponse> getJobExecutions(UUID id) {
        findJobOrThrow(id);
        return jobExecutionRepository.findByJobIdOrderByAttemptNumberDescStartedAtDesc(id)
                .stream()
                .map(JobExecutionResponse::from)
                .toList();
    }

    private Job findJobOrThrow(UUID id) {
        return jobRepository.findById(id).orElseThrow(() -> new JobNotFoundException(id));
    }
}
