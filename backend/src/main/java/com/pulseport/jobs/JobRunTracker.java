package com.pulseport.jobs;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Claims and closes rows in job_runs, each in its own short transaction, so the claim is committed
 * before any step starts and the outcome is recorded even if a step failed.
 */
@Component
@RequiredArgsConstructor
public class JobRunTracker {

    /** A RUNNING row older than this is treated as a crashed run (e.g. the instance restarted). */
    static final Duration STALE_RUN = Duration.ofMinutes(30);

    private final JobRunRepository jobRunRepository;
    private final Clock clock;

    /**
     * Claims the run for {@code runDate}. Returns empty when the date already has a successful or a
     * still-running run. A PARTIAL_FAILURE or stale RUNNING row is taken over and retried. A
     * concurrent first claim loses on the unique (job_name, run_date) constraint, which surfaces as
     * a DataIntegrityViolationException to the caller.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<JobRun> claim(String jobName, LocalDate runDate) {
        Instant now = Instant.now(clock);
        Optional<JobRun> existing = jobRunRepository.findForUpdate(jobName, runDate);
        if (existing.isPresent()) {
            JobRun run = existing.get();
            boolean finished = run.getStatus() == JobRunStatus.SUCCESS;
            boolean activelyRunning = run.getStatus() == JobRunStatus.RUNNING
                    && run.getStartedAt().isAfter(now.minus(STALE_RUN));
            if (finished || activelyRunning) {
                return Optional.empty();
            }
            run.setStatus(JobRunStatus.RUNNING);
            run.setStartedAt(now);
            run.setFinishedAt(null);
            return Optional.of(jobRunRepository.save(run));
        }
        return Optional.of(jobRunRepository.saveAndFlush(JobRun.builder()
                .jobName(jobName)
                .runDate(runDate)
                .status(JobRunStatus.RUNNING)
                .startedAt(now)
                .build()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public JobRun finish(Long runId, JobRunStatus status, String summary) {
        JobRun run = jobRunRepository.findById(runId).orElseThrow();
        run.setStatus(status);
        run.setSummary(summary);
        run.setFinishedAt(Instant.now(clock));
        return jobRunRepository.save(run);
    }

    @Transactional(readOnly = true)
    public Optional<JobRun> find(String jobName, LocalDate runDate) {
        return jobRunRepository.findByJobNameAndRunDate(jobName, runDate);
    }
}
