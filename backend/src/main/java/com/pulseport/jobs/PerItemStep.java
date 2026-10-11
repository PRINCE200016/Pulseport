package com.pulseport.jobs;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Base for daily job steps that handle candidates one by one, each in its own transaction, so one
 * failing item is counted and never undoes the others. Items must be idempotent (notifications
 * dedupe on ref_key; status changes re-check their condition).
 */
@Slf4j
abstract class PerItemStep<T> implements DailyJobStep {

    private final TransactionTemplate perItem;

    protected PerItemStep(PlatformTransactionManager transactionManager) {
        this.perItem = new TransactionTemplate(transactionManager);
        this.perItem.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    protected abstract List<T> candidates(LocalDate today);

    /** @return true if the item changed something (e.g. a notification was created), false if skipped */
    protected abstract boolean process(T item, LocalDate today);

    /** Short id of the item for error messages, never personal data. */
    protected abstract String describe(T item);

    @Override
    public StepResult run(LocalDate today) {
        List<T> items = candidates(today);
        int changed = 0;
        int skipped = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        for (T item : items) {
            try {
                Boolean result = perItem.execute(tx -> process(item, today));
                if (Boolean.TRUE.equals(result)) {
                    changed++;
                } else {
                    skipped++;
                }
            } catch (RuntimeException e) {
                log.error("Daily job step {} failed for {}", name(), describe(item), e);
                failed++;
                if (errors.size() < StepResult.MAX_ERRORS) {
                    errors.add(describe(item) + ": " + e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            }
        }
        return new StepResult(name(), items.size(), changed, skipped, failed, List.copyOf(errors));
    }

    /** The reminder threshold a number of days left falls under, e.g. 6 days with {1, 7, 15} gives 7. */
    static int threshold(long daysLeft, int[] ascendingThresholds) {
        for (int t : ascendingThresholds) {
            if (daysLeft <= t) {
                return t;
            }
        }
        return ascendingThresholds[ascendingThresholds.length - 1];
    }
}
