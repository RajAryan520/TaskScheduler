package com.taskscheduler.common.domain.enums;

public enum JobStatus {
    SCHEDULED,
    DISPATCHED,
    RUNNING,
    RETRY_WAIT,
    COMPLETED,
    FAILED,
    PAUSED,
    CANCELLED
}
