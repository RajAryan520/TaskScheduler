package com.taskscheduler.worker.handler;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.taskscheduler.common.dto.JobDispatchEvent;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class HttpWebhookTaskHandler implements TaskHandler {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public HttpWebhookTaskHandler(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public String getTaskType() {
        return "HTTP_WEBHOOK";
    }

    @Override
    public String execute(JobDispatchEvent event) {
        if (event.payload() == null || event.payload().isBlank()) {
            throw new IllegalArgumentException("HTTP_WEBHOOK requires a JSON payload with 'url'");
        }

        JsonNode node;
        try {
            node = objectMapper.readTree(event.payload());
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid JSON payload for HTTP_WEBHOOK", ex);
        }

        if (!node.hasNonNull("url") || node.get("url").asText().isBlank()) {
            throw new IllegalArgumentException("HTTP_WEBHOOK payload must include non-blank 'url'");
        }

        String url = node.get("url").asText().trim();
        String methodName = node.hasNonNull("method") ? node.get("method").asText().trim().toUpperCase() : "POST";
        HttpMethod method = HttpMethod.valueOf(methodName);

        RestClient.RequestBodySpec spec = restClient.method(method).uri(url);
        if (node.has("body") && !node.get("body").isNull() && method != HttpMethod.GET) {
            spec.contentType(MediaType.APPLICATION_JSON).body(node.get("body").toString());
        }

        ResponseEntity<String> response = spec.retrieve().toEntity(String.class);
        return "HTTP " + response.getStatusCode().value() + " from " + url;
    }
}
