package com.taskscheduler.scheduler.kafka;

import com.taskscheduler.common.dto.JobDispatchEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class JobEventPublisher {

    private final KafkaTemplate<String, JobDispatchEvent> kafkaTemplate;
    private final String dispatchTopic;

    public JobEventPublisher(
            KafkaTemplate<String, JobDispatchEvent> kafkaTemplate,
            @Value("${scheduler.kafka.dispatch-topic:task-dispatch-events}") String dispatchTopic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.dispatchTopic = dispatchTopic;
    }

    public void publish(JobDispatchEvent event) {
        try {
            SendResult<String, JobDispatchEvent> result = kafkaTemplate
                    .send(dispatchTopic, event.jobId().toString(), event)
                    .get(5, TimeUnit.SECONDS);

            log.info("Published jobId={} attempt={} to topic={} partition={} offset={}",
                    event.jobId(),
                    event.attemptNumber(),
                    dispatchTopic,
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing job " + event.jobId(), ex);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to publish job " + event.jobId() + " to Kafka", ex);
        }
    }
}
