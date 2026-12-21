package com.taskscheduler.scheduler.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CronServiceTest {

    private final CronService cronService = new CronService();

    @Test
    void validateAcceptsValidSixFieldCron() {
        cronService.validate("0 */5 * * * *");
    }

    @Test
    void validateRejectsBlankOrInvalidCron() {
        assertThrows(IllegalArgumentException.class, () -> cronService.validate(""));
        assertThrows(IllegalArgumentException.class, () -> cronService.validate("not-a-cron"));
    }

    @Test
    void computeNextRunAlignsToUtcBoundary() {
        Instant from = Instant.parse("2026-12-18T07:22:10Z");
        Instant next = cronService.computeNextRun("0 */5 * * * *", from);
        assertEquals(Instant.parse("2026-12-18T07:25:00Z"), next);
    }
}
