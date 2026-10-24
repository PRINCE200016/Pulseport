package com.pulseport.attendance;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** M7.13 (D60): a visit without a check-out is open for less than 180 minutes after check-in. */
class AttendanceRulesTest {

    private static final Instant NOW = Instant.parse("2026-10-24T10:00:00Z");

    private static boolean openAfter(Duration sinceCheckIn) {
        return AttendanceRules.isOpen(NOW.minus(sinceCheckIn), null, NOW);
    }

    @Test
    void openUntilTheHundredAndEightiethMinute() {
        assertThat(openAfter(Duration.ZERO)).isTrue();
        assertThat(openAfter(Duration.ofMinutes(179).plusSeconds(59))).isTrue();
        assertThat(openAfter(Duration.ofMinutes(180))).as("exactly 180 minutes: closed by the daily job").isFalse();
        assertThat(openAfter(Duration.ofMinutes(181))).isFalse();
        assertThat(AttendanceRules.openSince(NOW)).isEqualTo(Instant.parse("2026-10-24T07:00:00Z"));
        assertThat(AttendanceRules.AUTO_OUT_MINUTES).isEqualTo(180);
    }

    @Test
    void aCheckedOutVisitIsNeverOpen() {
        assertThat(AttendanceRules.isOpen(NOW.minusSeconds(60), NOW.minusSeconds(30), NOW)).isFalse();
    }
}
