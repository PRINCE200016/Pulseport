package com.pulseport.jobs;

import java.util.List;

/**
 * Outcome of one daily job step.
 *
 * @param candidates     items the step looked at
 * @param changed        items it changed
 * @param skipped        candidates that no longer qualified when re-checked (e.g. renewed meanwhile)
 * @param failed         items that failed; each failure is rolled back on its own
 * @param errors         short error descriptions, at most {@link #MAX_ERRORS}
 * @param warnings       items that need attention but were deliberately left unchanged
 * @param warningGymIds  ids behind the warnings, newest first, at most {@link #MAX_WARNING_IDS}
 */
public record StepResult(String step, int candidates, int changed, int skipped, int failed, List<String> errors,
                         int warnings, List<Long> warningGymIds) {

    public static final int MAX_ERRORS = 10;
    public static final int MAX_WARNING_IDS = 100;

    public StepResult(String step, int candidates, int changed, int skipped, int failed, List<String> errors) {
        this(step, candidates, changed, skipped, failed, errors, 0, List.of());
    }

    public boolean succeeded() {
        return failed == 0;
    }

    public StepResult withWarnings(int count, List<Long> gymIds) {
        return new StepResult(step, candidates, changed, skipped, failed, errors, count,
                gymIds.stream().limit(MAX_WARNING_IDS).toList());
    }

    public static StepResult crashed(String step, Exception e) {
        return new StepResult(step, 0, 0, 0, 1, List.of(e.getClass().getSimpleName() + ": " + e.getMessage()));
    }
}
