package com.pulseport.jobs;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PerItemStepTest {

    @ParameterizedTest
    @CsvSource({"15, 15", "14, 15", "8, 15", "7, 7", "2, 7", "1, 1", "0, 1"})
    void subscriptionThresholds(long daysLeft, int expected) {
        assertThat(PerItemStep.threshold(daysLeft, SubscriptionExpiryReminderStep.THRESHOLDS)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"7, 7", "4, 7", "3, 3", "2, 3", "1, 1", "0, 1"})
    void membershipThresholds(long daysLeft, int expected) {
        assertThat(PerItemStep.threshold(daysLeft, MembershipReminderStep.THRESHOLDS)).isEqualTo(expected);
    }
}
