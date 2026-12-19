package com.taskscheduler.worker.handler;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class TaskHandlerRegistry {

    private final Map<String, TaskHandler> handlers;

    public TaskHandlerRegistry(List<TaskHandler> handlerList) {
        this.handlers = handlerList.stream()
                .collect(Collectors.toUnmodifiableMap(
                        handler -> handler.getTaskType().trim().toUpperCase(),
                        Function.identity()
                ));
    }

    public TaskHandler getHandler(String taskType) {
        if (taskType == null || taskType.isBlank()) {
            throw new UnsupportedTaskTypeException(String.valueOf(taskType));
        }
        TaskHandler handler = handlers.get(taskType.trim().toUpperCase());
        if (handler == null) {
            throw new UnsupportedTaskTypeException(taskType);
        }
        return handler;
    }
}
