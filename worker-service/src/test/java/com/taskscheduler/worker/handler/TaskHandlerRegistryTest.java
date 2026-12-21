package com.taskscheduler.worker.handler;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskHandlerRegistryTest {

    @Test
    void resolvesHandlerCaseInsensitively() {
        TaskHandlerRegistry registry = new TaskHandlerRegistry(List.of(new LogTaskHandler(new ObjectMapper())));

        TaskHandler handler = registry.getHandler("log_task");
        assertEquals("LOG_TASK", handler.getTaskType());
    }

    @Test
    void throwsUnsupportedTaskTypeExceptionForUnknownType() {
        TaskHandlerRegistry registry = new TaskHandlerRegistry(List.of(new LogTaskHandler(new ObjectMapper())));

        assertThrows(UnsupportedTaskTypeException.class, () -> registry.getHandler("MISSING_TYPE"));
    }
}
