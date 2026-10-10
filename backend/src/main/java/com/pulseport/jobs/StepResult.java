package com.pulseport.jobs;

import java.util.List;

/**
 * Outcome of one daily job step.
 *
 * @param candidates items the step looked at
 * @param changed    items it changed
 * @param skipped    candidates that no longer qualified when re-checked (e.g. renewed meanwhile)
 * @param failed     items that failed; each failure is rolled back on its own
 * @param errors     short error descriptions, at most {@link #MAX_ERRORS}
 */
public record StepResult(String step, int candidates, int changed, int skipped, int failed, List<String> errors) {

    public static final int MAX_ERRORS = 10;

    public boolean succeeded() {
        return failed == 0;
    }

    public static StepResult crashed(String step, Exception e) {
        return new StepResult(step, 0, 0, 0, 1, List.of(e.getClass().getSimpleName() + ": " + e.getMessage()));
    }
}
