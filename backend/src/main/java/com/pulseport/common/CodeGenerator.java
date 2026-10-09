package com.pulseport.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class CodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(CodeGenerator.class);
    private final JdbcTemplate jdbcTemplate;

    public CodeGenerator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Generates a unique human-readable gym code (e.g., GYM0001, GYM0007)
     * using the Postgres sequence gym_code_seq.
     */
    public String nextGymCode() {
        try {
            Long nextVal = jdbcTemplate.queryForObject("SELECT nextval('gym_code_seq')", Long.class);
            if (nextVal != null) {
                return String.format("GYM%04d", nextVal);
            }
        } catch (Exception e) {
            log.warn("Failed to get sequence nextval('gym_code_seq'), falling back to timestamp suffix: {}", e.getMessage());
        }
        return "GYM" + (System.currentTimeMillis() % 10000);
    }

    /**
     * Generates a unique human-readable branch code (e.g., GYM0007-B01, GYM0007-B02).
     */
    public String nextBranchCode(String gymCode, int branchIndex) {
        return String.format("%s-B%02d", gymCode, branchIndex);
    }

    /**
     * Generates a unique human-readable member code (e.g., GYM0007-M0123).
     */
    public String nextMemberCode(String gymCode, long memberIndex) {
        return String.format("%s-M%04d", gymCode, memberIndex);
    }
}
