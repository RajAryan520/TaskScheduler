package com.taskscheduler.worker.handler;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.taskscheduler.common.dto.JobDispatchEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LogTaskHandler implements TaskHandler {

    private final ObjectMapper objectMapper;

    public LogTaskHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String getTaskType() {
        return "LOG_TASK";
    }

    @Override
    public String execute(JobDispatchEvent event) {
        String message = "Executing LOG_TASK for job " + event.name();
        long sleepMs = 0L;

        if (event.payload() != null && !event.payload().isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(event.payload());
                if (node.hasNonNull("message")) {
                    message = node.get("message").asText();
                }
                if (node.hasNonNull("sleepMs")) {
                    sleepMs = Math.max(0L, node.get("sleepMs").asLong());
                }
            } catch (Exception ex) {
                log.warn("Could not parse LOG_TASK JSON payload for jobId={}; using raw payload", event.jobId());
                message = event.payload();
            }
        }

        if (sleepMs > 0) {
            try {
                Thread.sleep(sleepMs);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("LOG_TASK interrupted for jobId=" + event.jobId(), ex);
            }
        }

        log.info("[LOG_TASK] jobId={} attempt={} message='{}'", event.jobId(), event.attemptNumber(), message);
        return "Logged: " + message;
    }
}
