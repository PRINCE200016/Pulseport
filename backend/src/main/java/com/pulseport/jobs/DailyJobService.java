package com.pulseport.jobs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

@Service
public class DailyJobService {

    private static final Logger log = LoggerFactory.getLogger(DailyJobService.class);
    public static final String DAILY_JOB_NAME = "DAILY_SCHEDULED_JOB";
    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Kolkata");

    private final JobRunRepository jobRunRepository;

    public DailyJobService(JobRunRepository jobRunRepository) {
        this.jobRunRepository = jobRunRepository;
    }

    @Transactional
    public DailyJobResult runDailyJob() {
        return runDailyJob(LocalDate.now(DEFAULT_ZONE));
    }

    @Transactional
    public DailyJobResult runDailyJob(LocalDate runDate) {
        log.info("Checking daily scheduled job execution for date: {}", runDate);

        Optional<JobRun> existingRun = jobRunRepository.findByJobNameAndRunDate(DAILY_JOB_NAME, runDate);
        if (existingRun.isPresent()) {
            JobRun run = existingRun.get();
            log.info("Daily job already executed on {}. Status: {}, Summary: {}", runDate, run.getStatus(), run.getSummary());
            return new DailyJobResult(run.getId(), runDate, run.getStatus(), true, run.getSummary());
        }

        Instant startedAt = Instant.now();
        log.info("Starting daily scheduled job for date: {}", runDate);

        // Foundation Phase 0: Pipeline steps placeholder.
        // In Phase 1 & 2:
        // 1. Gym subscription status transitions (ACTIVE -> GRACE -> BLOCKED)
        // 2. Subscription expiry reminders to Gym Owners
        // 3. Membership expiry transitions and renewal reminders
        // 4. Inactive member detection and comeback nudges
        // 5. Streak reset for broken streaks
        // 6. 30-day Buddy chat cleanup
        // 7. Retention cleanup for deleted gyms

        Instant finishedAt = Instant.now();
        String summary = String.format("Daily job completed successfully for %s. (Phase 0 baseline)", runDate);

        JobRun jobRun = JobRun.builder()
                .jobName(DAILY_JOB_NAME)
                .runDate(runDate)
                .status("SUCCESS")
                .startedAt(startedAt)
                .finishedAt(finishedAt)
                .summary(summary)
                .build();

        JobRun saved = jobRunRepository.save(jobRun);
        log.info("Daily scheduled job completed. JobRun ID: {}", saved.getId());

        return new DailyJobResult(saved.getId(), runDate, saved.getStatus(), false, summary);
    }

    public record DailyJobResult(Long id, LocalDate runDate, String status, boolean alreadyRan, String summary) {
    }
}
