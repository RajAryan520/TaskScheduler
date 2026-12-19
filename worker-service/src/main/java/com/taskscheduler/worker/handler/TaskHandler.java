package com.taskscheduler.worker.handler;

import com.taskscheduler.common.dto.JobDispatchEvent;

public interface TaskHandler {

    String getTaskType();

    String execute(JobDispatchEvent event);
}
