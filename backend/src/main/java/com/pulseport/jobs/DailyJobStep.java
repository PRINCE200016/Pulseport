package com.pulseport.jobs;

import java.time.LocalDate;

/**
 * One step of the daily job (spec 4.10). Steps run in ascending {@link #order()}; each manages
 * its own transactions so a failure in one step never rolls back another. Steps must be
 * idempotent: running them again on the same date changes nothing further.
 */
public interface DailyJobStep {

    String name();

    int order();

    StepResult run(LocalDate today);
}
