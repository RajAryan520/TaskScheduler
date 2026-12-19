package com.taskscheduler.worker.handler;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.taskscheduler.common.dto.JobDispatchEvent;
import org.springframework.stereotype.Component;

@Component
public class SimulatedFailTaskHandler implements TaskHandler {

    private final ObjectMapper objectMapper;

    public SimulatedFailTaskHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String getTaskType() {
        return "SIMULATED_FAIL";
    }

    @Override
    public String execute(JobDispatchEvent event) {
        int failAttempts = 3;
        if (event.payload() != null && !event.payload().isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(event.payload());
                if (node.hasNonNull("failAttempts")) {
                    failAttempts = node.get("failAttempts").asInt(3);
                }
            } catch (Exception ex) {
                throw new IllegalArgumentException("Invalid JSON payload for SIMULATED_FAIL", ex);
            }
        }

        if (event.attemptNumber() <= failAttempts) {
            throw new IllegalStateException(
                    "Simulated failure on attempt " + event.attemptNumber() + " (configured failAttempts=" + failAttempts + ")"
            );
        }

        return "Simulated task succeeded on attempt " + event.attemptNumber();
    }
}
