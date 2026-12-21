package com.taskscheduler.scheduler.service;

import com.taskscheduler.common.domain.entity.Job;
import com.taskscheduler.common.domain.enums.JobStatus;
import com.taskscheduler.common.domain.enums.JobType;
import com.taskscheduler.common.repository.JobExecutionRepository;
import com.taskscheduler.common.repository.JobRepository;
import com.taskscheduler.scheduler.dto.CreateJobRequest;
import com.taskscheduler.scheduler.dto.JobResponse;
import com.taskscheduler.scheduler.exception.InvalidJobStateException;
import com.taskscheduler.scheduler.exception.JobNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private JobExecutionRepository jobExecutionRepository;

    private JobService jobService;

    @BeforeEach
    void setUp() {
        jobService = new JobService(
                jobRepository,
                jobExecutionRepository,
                new CronService(),
                3,
                Set.of("LOG_TASK", "HTTP_WEBHOOK", "SIMULATED_FAIL")
        );
    }

    @Test
    void createOneTimeJobUsesDefaultMaxRetriesAndScheduledStatus() {
        UUID id = UUID.randomUUID();
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> {
            Job job = inv.getArgument(0);
            job.setId(id);
            return job;
        });

        CreateJobRequest request = new CreateJobRequest(
                "test-job",
                "log_task",
                "{\"message\":\"hi\"}",
                JobType.ONE_TIME,
                null,
                null,
                null
        );

        JobResponse response = jobService.createJob(request);

        assertEquals(id, response.id());
        assertEquals("LOG_TASK", response.taskType());
        assertEquals(JobStatus.SCHEDULED, response.status());
        assertEquals(3, response.maxRetries());
        assertNotNull(response.nextRunAt());
    }

    @Test
    void createJobRejectsUnsupportedTaskType() {
        CreateJobRequest request = new CreateJobRequest(
                "bad-job",
                "UNKNOWN_TYPE",
                null,
                JobType.ONE_TIME,
                null,
                null,
                null
        );

        assertThrows(IllegalArgumentException.class, () -> jobService.createJob(request));
    }

    @Test
    void pauseAndResumeTransitionsJobState() {
        UUID id = UUID.randomUUID();
        Job job = new Job();
        job.setId(id);
        job.setJobType(JobType.ONE_TIME);
        job.setStatus(JobStatus.SCHEDULED);
        job.setNextRunAt(Instant.now());

        when(jobRepository.findById(id)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));

        JobResponse paused = jobService.pauseJob(id);
        assertEquals(JobStatus.PAUSED, paused.status());

        JobResponse resumed = jobService.resumeJob(id);
        assertEquals(JobStatus.SCHEDULED, resumed.status());
    }

    @Test
    void pauseCompletedJobThrowsInvalidJobStateException() {
        UUID id = UUID.randomUUID();
        Job job = new Job();
        job.setId(id);
        job.setStatus(JobStatus.COMPLETED);

        when(jobRepository.findById(id)).thenReturn(Optional.of(job));

        assertThrows(InvalidJobStateException.class, () -> jobService.pauseJob(id));
    }

    @Test
    void getMissingJobThrowsJobNotFoundException() {
        UUID id = UUID.randomUUID();
        when(jobRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(JobNotFoundException.class, () -> jobService.getJob(id));
    }
}
