package com.taskscheduler.scheduler.poller;

import com.taskscheduler.common.domain.entity.Job;
import com.taskscheduler.common.domain.enums.JobStatus;
import com.taskscheduler.common.dto.JobDispatchEvent;
import com.taskscheduler.common.repository.JobRepository;
import com.taskscheduler.scheduler.kafka.JobEventPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@ConditionalOnProperty(name = "scheduler.poller.enabled", havingValue = "true", matchIfMissing = true)
public class JobPoller {

    private final JobRepository jobRepository;
    private final JobEventPublisher jobEventPublisher;
    private final TransactionTemplate transactionTemplate;
    private final String instanceId;
    private final int batchSize;

    public JobPoller(
            JobRepository jobRepository,
            JobEventPublisher jobEventPublisher,
            TransactionTemplate transactionTemplate,
            @Value("${scheduler.instance-id:scheduler-1}") String instanceId,
            @Value("${scheduler.poller.batch-size:10}") int batchSize
    ) {
        this.jobRepository = jobRepository;
        this.jobEventPublisher = jobEventPublisher;
        this.transactionTemplate = transactionTemplate;
        this.instanceId = instanceId;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${scheduler.poller.interval-ms:1000}")
    public void pollAndDispatch() {
        List<Job> claimedJobs = transactionTemplate.execute(
                status -> jobRepository.claimDueJobs(instanceId, batchSize)
        );

        if (claimedJobs == null || claimedJobs.isEmpty()) {
            return;
        }

        log.debug("Instance {} claimed {} due job(s)", instanceId, claimedJobs.size());

        for (Job job : claimedJobs) {
            JobDispatchEvent event = new JobDispatchEvent(
                    job.getId(),
                    job.getName(),
                    job.getTaskType(),
                    job.getPayload(),
                    job.getJobType(),
                    job.getRetryCount() + 1,
                    Instant.now()
            );

            try {
                jobEventPublisher.publish(event);
            } catch (Exception ex) {
                log.error("Failed to publish jobId={} to Kafka; reverting DISPATCHED state", job.getId(), ex);
                JobStatus rollbackStatus = job.getRetryCount() > 0 ? JobStatus.RETRY_WAIT : JobStatus.SCHEDULED;
                transactionTemplate.executeWithoutResult(
                        status -> jobRepository.revertDispatchedJob(job.getId(), rollbackStatus)
                );
            }
        }
    }
}
