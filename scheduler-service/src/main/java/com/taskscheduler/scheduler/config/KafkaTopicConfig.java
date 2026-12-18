package com.taskscheduler.scheduler.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic taskDispatchTopic(
            @Value("${scheduler.kafka.dispatch-topic:task-dispatch-events}") String topicName,
            @Value("${scheduler.kafka.partitions:4}") int partitions
    ) {
        return TopicBuilder.name(topicName)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic taskDlqTopic(
            @Value("${scheduler.kafka.dlq-topic:task-dlq-events}") String dlqTopicName
    ) {
        return TopicBuilder.name(dlqTopicName)
                .partitions(1)
                .replicas(1)
                .build();
    }
}
