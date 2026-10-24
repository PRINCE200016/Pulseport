package com.pulseport.jobs;

import com.pulseport.attendance.AttendanceRepository;
import com.pulseport.attendance.AttendanceRules;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Closes visits left open (M7.13, D60): a visit without a check-out counts as "inside" for 180
 * minutes only, so every visit older than that gets check_out_at = check_in_at + 180 minutes, across
 * all gyms. Uses the real clock, like the token cleanup: an open visit is stale whatever date the job
 * runs for. Idempotent: closed visits are never touched again.
 */
@Component
public class AutoCheckOutStep implements DailyJobStep {

    public static final String NAME = "AUTO_CHECK_OUT";

    private final AttendanceRepository attendanceRepository;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public AutoCheckOutStep(AttendanceRepository attendanceRepository, Clock clock, PlatformTransactionManager transactionManager) {
        this.attendanceRepository = attendanceRepository;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public int order() {
        return 650;
    }

    @Override
    public StepResult run(LocalDate today) {
        Integer closed = transaction.execute(tx -> attendanceRepository.autoCheckOut(AttendanceRules.openSince(clock.instant()),
                AttendanceRules.AUTO_OUT_MINUTES));
        int count = closed == null ? 0 : closed;
        return new StepResult(NAME, count, count, 0, 0, List.of());
    }
}
