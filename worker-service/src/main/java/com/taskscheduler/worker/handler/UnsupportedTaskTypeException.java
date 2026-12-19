package com.taskscheduler.worker.handler;

public class UnsupportedTaskTypeException extends RuntimeException {

    public UnsupportedTaskTypeException(String taskType) {
        super("No TaskHandler registered for taskType: " + taskType);
    }
}
