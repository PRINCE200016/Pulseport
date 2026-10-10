package com.pulseport.jobs;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.common.PlatformTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Runs the daily job (spec 4.10, D12): triggered once a day by POST /api/v1/internal/jobs/daily.
 *
 * <ul>
 *   <li>Idempotent per platform date via job_runs: a successful date is never run twice, and two
 *       simultaneous triggers run it only once. A date that ended in PARTIAL_FAILURE may be
 *       retried; every step is state-based, so a retry only finishes what failed.</li>
 *   <li>Steps run in order, each with its own transactions; a failing step is recorded and the
 *       remaining steps still run.</li>
 * </ul>
 */
@Service
@Slf4j
public class DailyJobService {

    public static final String DAILY_JOB_NAME = "DAILY_SCHEDULED_JOB";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final JobRunTracker jobRunTracker;
    private final List<DailyJobStep> steps;
    private final Clock clock;

    public DailyJobService(JobRunTracker jobRunTracker, List<DailyJobStep> steps, Clock clock) {
        this.jobRunTracker = jobRunTracker;
        this.steps = steps.stream().sorted(Comparator.comparingInt(DailyJobStep::order)).toList();
        this.clock = clock;
    }

    /** Runs the job for today's platform date (Asia/Kolkata). */
    public DailyJobResult runDailyJob() {
        return runDailyJob(PlatformTime.today(clock));
    }

    public DailyJobResult runDailyJob(LocalDate runDate) {
        Optional<JobRun> claimed;
        try {
            claimed = jobRunTracker.claim(DAILY_JOB_NAME, runDate);
        } catch (DataIntegrityViolationException concurrentFirstClaim) {
            claimed = Optional.empty();
        }
        if (claimed.isEmpty()) {
            JobRun existing = jobRunTracker.find(DAILY_JOB_NAME, runDate).orElseThrow();
            log.info("Daily job for {} already {}; skipping", runDate, existing.getStatus());
            return new DailyJobResult(existing.getId(), runDate, existing.getStatus(), true, parse(existing.getSummary()));
        }

        log.info("Daily job for {} started", runDate);
        List<StepResult> results = new ArrayList<>();
        for (DailyJobStep step : steps) {
            StepResult result;
            try {
                result = step.run(runDate);
            } catch (Exception e) {
                log.error("Daily job step {} failed for {}", step.name(), runDate, e);
                result = StepResult.crashed(step.name(), e);
            }
            log.info("Daily job step {}: {}", step.name(), result);
            results.add(result);
        }

        JobRunStatus status = results.stream().allMatch(StepResult::succeeded)
                ? JobRunStatus.SUCCESS : JobRunStatus.PARTIAL_FAILURE;
        JobRun finished = jobRunTracker.finish(claimed.get().getId(), status, write(results));
        log.info("Daily job for {} finished: {}", runDate, status);
        return new DailyJobResult(finished.getId(), runDate, status, false, results);
    }

    private static String write(List<StepResult> results) {
        try {
            return JSON.writeValueAsString(results);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<StepResult> parse(String summary) {
        if (summary == null || !summary.startsWith("[")) {
            return List.of();
        }
        try {
            return JSON.readValue(summary, new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    /** Response of the daily job endpoint: per-step counts, or the earlier run's counts if alreadyRan. */
    public record DailyJobResult(Long id, LocalDate runDate, JobRunStatus status, boolean alreadyRan,
                                 List<StepResult> steps) {}
}
