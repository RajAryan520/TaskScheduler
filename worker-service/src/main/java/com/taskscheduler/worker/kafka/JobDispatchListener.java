package com.taskscheduler.worker.kafka;

import com.taskscheduler.common.dto.JobDispatchEvent;
import com.taskscheduler.worker.service.WorkerExecutionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;

@Slf4j
@Component
public class JobDispatchListener {

    private final WorkerExecutionService workerExecutionService;
    private final ThreadPoolTaskExecutor workerTaskExecutor;
    private final Semaphore backpressureSemaphore;

    public JobDispatchListener(
            WorkerExecutionService workerExecutionService,
            @Qualifier("workerTaskExecutor") ThreadPoolTaskExecutor workerTaskExecutor,
            Semaphore backpressureSemaphore
    ) {
        this.workerExecutionService = workerExecutionService;
        this.workerTaskExecutor = workerTaskExecutor;
        this.backpressureSemaphore = backpressureSemaphore;
    }

    @KafkaListener(
            topics = "${worker.kafka.dispatch-topic:task-dispatch-events}",
            groupId = "${spring.kafka.consumer.group-id:task-worker-group}"
    )
    public void onMessage(JobDispatchEvent event, Acknowledgment ack) {
        try {
            backpressureSemaphore.acquire();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while waiting for worker capacity for jobId={}", event.jobId());
            return;
        }

        try {
            CompletableFuture
                    .runAsync(() -> workerExecutionService.execute(event), workerTaskExecutor)
                    .whenComplete((ignored, ex) -> {
                        backpressureSemaphore.release();
                        if (ex != null) {
                            log.error("Unhandled async execution error for jobId={}", event.jobId(), ex);
                        }
                    });
            ack.acknowledge();
        } catch (Exception ex) {
            backpressureSemaphore.release();
            throw ex;
        }
    }
}
