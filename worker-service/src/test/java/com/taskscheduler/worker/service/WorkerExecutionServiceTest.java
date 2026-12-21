package com.taskscheduler.worker.service;

import com.taskscheduler.common.domain.entity.Job;
import com.taskscheduler.common.domain.entity.JobExecution;
import com.taskscheduler.common.domain.enums.ExecutionStatus;
import com.taskscheduler.common.domain.enums.JobStatus;
import com.taskscheduler.common.domain.enums.JobType;
import com.taskscheduler.common.dto.JobDispatchEvent;
import com.taskscheduler.common.repository.JobExecutionRepository;
import com.taskscheduler.common.repository.JobRepository;
import com.taskscheduler.worker.handler.LogTaskHandler;
import com.taskscheduler.worker.handler.SimulatedFailTaskHandler;
import com.taskscheduler.worker.handler.TaskHandlerRegistry;
import com.taskscheduler.worker.kafka.DlqPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkerExecutionServiceTest {

    @Mock
    private JobRepository jobRepository;

    @Mock
    private JobExecutionRepository jobExecutionRepository;

    @Mock
    private DlqPublisher dlqPublisher;

    @Mock
    private PlatformTransactionManager transactionManager;

    private WorkerExecutionService workerExecutionService;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        TaskHandlerRegistry registry = new TaskHandlerRegistry(List.of(
                new LogTaskHandler(objectMapper),
                new SimulatedFailTaskHandler(objectMapper)
        ));
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        workerExecutionService = new WorkerExecutionService(
                jobRepository,
                jobExecutionRepository,
                registry,
                dlqPublisher,
                transactionTemplate,
                "worker-1",
                2L
        );
    }

    @Test
    void oneTimeJobSuccessMarksCompleted() {
        UUID jobId = UUID.randomUUID();
        UUID execId = UUID.randomUUID();
        Job job = dispatchedJob(jobId, JobType.ONE_TIME, 0, 3);
        JobExecution execution = new JobExecution();
        execution.setId(execId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobExecutionRepository.save(any(JobExecution.class))).thenAnswer(inv -> {
            JobExecution saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(execId);
            }
            return saved;
        });
        when(jobExecutionRepository.findById(execId)).thenReturn(Optional.of(execution));

        JobDispatchEvent event = new JobDispatchEvent(
                jobId, "log-job", "LOG_TASK", "{\"message\":\"ok\"}", JobType.ONE_TIME, 1, Instant.now()
        );

        workerExecutionService.execute(event);

        assertEquals(JobStatus.COMPLETED, job.getStatus());
        assertEquals(ExecutionStatus.SUCCESS, execution.getStatus());
        verify(dlqPublisher, never()).publish(any(), any());
    }

    @Test
    void cronJobSuccessReschedulesAndResetsRetryCount() {
        UUID jobId = UUID.randomUUID();
        UUID execId = UUID.randomUUID();
        Job job = dispatchedJob(jobId, JobType.CRON, 2, 3);
        job.setCronExpression("0 */5 * * * *");
        JobExecution execution = new JobExecution();
        execution.setId(execId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobExecutionRepository.save(any(JobExecution.class))).thenAnswer(inv -> {
            JobExecution saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(execId);
            }
            return saved;
        });
        when(jobExecutionRepository.findById(execId)).thenReturn(Optional.of(execution));

        JobDispatchEvent event = new JobDispatchEvent(
                jobId, "cron-job", "LOG_TASK", "{\"message\":\"tick\"}", JobType.CRON, 3, Instant.now()
        );

        workerExecutionService.execute(event);

        assertEquals(JobStatus.SCHEDULED, job.getStatus());
        assertEquals(0, job.getRetryCount());
        assertTrue(job.getNextRunAt().isAfter(Instant.now().minusSeconds(1)));
    }

    @Test
    void retryableFailureSchedulesExponentialBackoffInRetryWait() {
        UUID jobId = UUID.randomUUID();
        UUID execId = UUID.randomUUID();
        Job job = dispatchedJob(jobId, JobType.ONE_TIME, 1, 3);
        JobExecution execution = new JobExecution();
        execution.setId(execId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobExecutionRepository.save(any(JobExecution.class))).thenAnswer(inv -> {
            JobExecution saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(execId);
            }
            return saved;
        });
        when(jobExecutionRepository.findById(execId)).thenReturn(Optional.of(execution));

        JobDispatchEvent event = new JobDispatchEvent(
                jobId, "flaky-job", "SIMULATED_FAIL", "{\"failAttempts\":3}", JobType.ONE_TIME, 2, Instant.now()
        );

        workerExecutionService.execute(event);

        assertEquals(JobStatus.RETRY_WAIT, job.getStatus());
        assertEquals(2, job.getRetryCount());
        assertEquals(ExecutionStatus.FAILED, execution.getStatus());
        long delaySeconds = Duration.between(execution.getFinishedAt(), job.getNextRunAt()).getSeconds();
        assertEquals(4L, delaySeconds); // baseDelay(2) * 2^1 = 4s
        verify(dlqPublisher, never()).publish(any(), any());
    }

    @Test
    void exhaustedRetriesMarksJobFailedAndPublishesToDlq() {
        UUID jobId = UUID.randomUUID();
        UUID execId = UUID.randomUUID();
        Job job = dispatchedJob(jobId, JobType.ONE_TIME, 3, 3);
        JobExecution execution = new JobExecution();
        execution.setId(execId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobExecutionRepository.save(any(JobExecution.class))).thenAnswer(inv -> {
            JobExecution saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(execId);
            }
            return saved;
        });
        when(jobExecutionRepository.findById(execId)).thenReturn(Optional.of(execution));

        JobDispatchEvent event = new JobDispatchEvent(
                jobId, "dead-job", "SIMULATED_FAIL", "{\"failAttempts\":5}", JobType.ONE_TIME, 4, Instant.now()
        );

        workerExecutionService.execute(event);

        assertEquals(JobStatus.FAILED, job.getStatus());
        assertEquals(ExecutionStatus.FAILED, execution.getStatus());
        verify(dlqPublisher).publish(eq(event), any());
    }

    @Test
    void unsupportedTaskTypeFailsImmediatelyWithoutRetry() {
        UUID jobId = UUID.randomUUID();
        UUID execId = UUID.randomUUID();
        Job job = dispatchedJob(jobId, JobType.ONE_TIME, 0, 3);
        JobExecution execution = new JobExecution();
        execution.setId(execId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jobExecutionRepository.save(any(JobExecution.class))).thenAnswer(inv -> {
            JobExecution saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(execId);
            }
            return saved;
        });
        when(jobExecutionRepository.findById(execId)).thenReturn(Optional.of(execution));

        JobDispatchEvent event = new JobDispatchEvent(
                jobId, "bad-type", "NON_EXISTENT", "{}", JobType.ONE_TIME, 1, Instant.now()
        );

        workerExecutionService.execute(event);

        assertEquals(JobStatus.FAILED, job.getStatus());
        assertEquals(0, job.getRetryCount());
        verify(dlqPublisher).publish(eq(event), any());
    }

    @Test
    void skipsCancelledJob() {
        UUID jobId = UUID.randomUUID();
        Job job = dispatchedJob(jobId, JobType.ONE_TIME, 0, 3);
        job.setStatus(JobStatus.CANCELLED);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));

        JobDispatchEvent event = new JobDispatchEvent(
                jobId, "cancelled-job", "LOG_TASK", "{}", JobType.ONE_TIME, 1, Instant.now()
        );

        workerExecutionService.execute(event);

        verify(jobExecutionRepository, never()).save(any());
        verify(dlqPublisher, never()).publish(any(), any());
    }

    private Job dispatchedJob(UUID id, JobType type, int retryCount, int maxRetries) {
        Job job = new Job();
        job.setId(id);
        job.setName("test");
        job.setTaskType("LOG_TASK");
        job.setJobType(type);
        job.setStatus(JobStatus.DISPATCHED);
        job.setRetryCount(retryCount);
        job.setMaxRetries(maxRetries);
        job.setNextRunAt(Instant.now());
        return job;
    }
}
