package com.pulseport.common;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Human-readable codes (D16). All numbers come from the database, so codes stay unique under
 * concurrent approvals and across application restarts:
 * <ul>
 *   <li>gym code {@code GYM0007} from the {@code gym_code_seq} sequence;</li>
 *   <li>branch code {@code GYM0007-B01} from {@code gyms.last_branch_no};</li>
 *   <li>member code {@code GYM0007-M0001} from {@code gyms.last_member_no}.</li>
 * </ul>
 * Per-gym counters are incremented with a single {@code UPDATE ... RETURNING}, which Postgres
 * executes atomically under a row lock. When called inside a transaction the increment is part of
 * it, so a rolled-back approval does not consume a number.
 */
@Component
public class CodeGenerator {

    private final JdbcTemplate jdbcTemplate;

    public CodeGenerator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String nextGymCode() {
        Long next = jdbcTemplate.queryForObject("SELECT nextval('gym_code_seq')", Long.class);
        return formatGymCode(next);
    }

    public String nextBranchCode(Long gymId, String gymCode) {
        return formatBranchCode(gymCode, increment(gymId, "last_branch_no"));
    }

    public String nextMemberCode(Long gymId, String gymCode) {
        return formatMemberCode(gymCode, increment(gymId, "last_member_no"));
    }

    public static String formatGymCode(long number) {
        return String.format("GYM%04d", number);
    }

    public static String formatBranchCode(String gymCode, long number) {
        return String.format("%s-B%02d", gymCode, number);
    }

    public static String formatMemberCode(String gymCode, long number) {
        return String.format("%s-M%04d", gymCode, number);
    }

    private long increment(Long gymId, String column) {
        // column is one of two internal constants, never user input
        Long next = jdbcTemplate.queryForObject(
                "UPDATE gyms SET " + column + " = " + column + " + 1 WHERE id = ? RETURNING " + column,
                Long.class, gymId);
        if (next == null) {
            throw new IllegalStateException("Gym " + gymId + " not found while generating a code");
        }
        return next;
    }
}
