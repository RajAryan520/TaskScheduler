package com.taskscheduler.scheduler.controller;

import com.taskscheduler.common.domain.enums.JobStatus;
import com.taskscheduler.scheduler.dto.CreateJobRequest;
import com.taskscheduler.scheduler.dto.JobExecutionResponse;
import com.taskscheduler.scheduler.dto.JobResponse;
import com.taskscheduler.scheduler.service.JobService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    public ResponseEntity<JobResponse> createJob(@Valid @RequestBody CreateJobRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jobService.createJob(request));
    }

    @GetMapping
    public ResponseEntity<List<JobResponse>> getJobs(@RequestParam(required = false) JobStatus status) {
        return ResponseEntity.ok(jobService.getJobs(status));
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJob(@PathVariable UUID id) {
        return ResponseEntity.ok(jobService.getJob(id));
    }

    @PostMapping("/{id}/pause")
    public ResponseEntity<JobResponse> pauseJob(@PathVariable UUID id) {
        return ResponseEntity.ok(jobService.pauseJob(id));
    }

    @PostMapping("/{id}/resume")
    public ResponseEntity<JobResponse> resumeJob(@PathVariable UUID id) {
        return ResponseEntity.ok(jobService.resumeJob(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<JobResponse> cancelJob(@PathVariable UUID id) {
        return ResponseEntity.ok(jobService.cancelJob(id));
    }

    @GetMapping("/{id}/executions")
    public ResponseEntity<List<JobExecutionResponse>> getJobExecutions(@PathVariable UUID id) {
        return ResponseEntity.ok(jobService.getJobExecutions(id));
    }
}
