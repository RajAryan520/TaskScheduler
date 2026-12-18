package com.taskscheduler.scheduler.service;

import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

@Service
public class CronService {

    public void validate(String cronExpression) {
        if (cronExpression == null || cronExpression.isBlank()) {
            throw new IllegalArgumentException("cronExpression is required for CRON jobs");
        }
        try {
            CronExpression.parse(cronExpression.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid cronExpression: " + ex.getMessage(), ex);
        }
    }

    public Instant computeNextRun(String cronExpression, Instant from) {
        CronExpression parsed = CronExpression.parse(cronExpression.trim());
        ZonedDateTime next = parsed.next(from.atZone(ZoneOffset.UTC));
        if (next == null) {
            throw new IllegalArgumentException("Cron expression has no future execution time: " + cronExpression);
        }
        return next.toInstant();
    }
}
