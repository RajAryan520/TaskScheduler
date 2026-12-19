package com.taskscheduler.worker.service;

import com.taskscheduler.common.dto.JobDispatchEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class WorkerExecutionService {

    public void execute(JobDispatchEvent event) {
        log.info("Received jobId={} taskType={} attempt={}", event.jobId(), event.taskType(), event.attemptNumber());
    }
}
