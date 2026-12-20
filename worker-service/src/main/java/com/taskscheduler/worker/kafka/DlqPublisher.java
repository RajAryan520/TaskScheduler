package com.taskscheduler.worker.kafka;

import com.taskscheduler.common.dto.JobDispatchEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class DlqPublisher {

    private final KafkaTemplate<String, JobDispatchEvent> kafkaTemplate;
    private final String dlqTopic;

    public DlqPublisher(
            KafkaTemplate<String, JobDispatchEvent> kafkaTemplate,
            @Value("${worker.kafka.dlq-topic:task-dlq-events}") String dlqTopic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.dlqTopic = dlqTopic;
    }

    public void publish(JobDispatchEvent event, String reason) {
        try {
            kafkaTemplate.send(dlqTopic, event.jobId().toString(), event).get(5, TimeUnit.SECONDS);
            log.warn("Sent jobId={} attempt={} to DLQ topic={} reason='{}'",
                    event.jobId(), event.attemptNumber(), dlqTopic, reason);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while sending jobId={} to DLQ", event.jobId(), ex);
        } catch (Exception ex) {
            log.error("Failed to send jobId={} to DLQ topic={}", event.jobId(), dlqTopic, ex);
        }
    }
}
