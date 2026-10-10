package com.pulseport.jobs;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DailyJobServiceTest {

    @Test
    @DisplayName("run date is today's date in India time from the injected clock, not the UTC date")
    void usesPlatformDateFromClock() {
        // 19:00 UTC on 9 Oct is 00:30 IST on 10 Oct, when cron-job.org triggers the job.
        Clock clock = Clock.fixed(Instant.parse("2026-10-09T19:00:00Z"), ZoneOffset.UTC);
        JobRunTracker tracker = mock(JobRunTracker.class);
        JobRun run = JobRun.builder().id(1L).status(JobRunStatus.RUNNING).build();
        when(tracker.claim(anyString(), any())).thenReturn(Optional.of(run));
        when(tracker.finish(eq(1L), any(), anyString())).thenReturn(run);

        new DailyJobService(tracker, List.of(), clock).runDailyJob();

        verify(tracker).claim(DailyJobService.DAILY_JOB_NAME, LocalDate.of(2026, 10, 10));
    }

    @Test
    @DisplayName("steps run in ascending order regardless of registration order")
    void stepsRunInOrder() {
        JobRunTracker tracker = mock(JobRunTracker.class);
        JobRun run = JobRun.builder().id(1L).status(JobRunStatus.RUNNING).build();
        when(tracker.claim(anyString(), any())).thenReturn(Optional.of(run));
        when(tracker.finish(eq(1L), any(), anyString())).thenReturn(run);

        DailyJobService.DailyJobResult result = new DailyJobService(tracker,
                List.of(step("THIRD", 300), step("FIRST", 100), step("SECOND", 200)), Clock.systemUTC())
                .runDailyJob(LocalDate.of(2026, 10, 10));

        assertThat(result.steps()).extracting(StepResult::step).containsExactly("FIRST", "SECOND", "THIRD");
        assertThat(result.status()).isEqualTo(JobRunStatus.SUCCESS);
    }

    private static DailyJobStep step(String name, int order) {
        return new DailyJobStep() {
            public String name() { return name; }
            public int order() { return order; }
            public StepResult run(LocalDate today) { return new StepResult(name, 0, 0, 0, 0, List.of()); }
        };
    }
}
