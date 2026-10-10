package com.pulseport.gym;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SubscriptionCoverageTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 10);

    @Test
    @DisplayName("current covers today; early renewal is upcoming; paidUntil is the last end date")
    void currentAndUpcoming() {
        GymSubscription current = sub(1, "2026-10-01", "2026-10-31");
        GymSubscription renewal = sub(2, "2026-11-01", "2026-11-30");

        SubscriptionCoverage coverage = SubscriptionCoverage.of(List.of(renewal, current), TODAY);

        assertThat(coverage.current()).isSameAs(current);
        assertThat(coverage.upcoming()).isSameAs(renewal);
        assertThat(coverage.paidUntil()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    @DisplayName("in grace: no period covers today, so current is the most recently ended one")
    void inGrace() {
        GymSubscription older = sub(1, "2026-08-01", "2026-08-31");
        GymSubscription ended = sub(2, "2026-09-01", "2026-10-07");

        SubscriptionCoverage coverage = SubscriptionCoverage.of(List.of(older, ended), TODAY);

        assertThat(coverage.current()).isSameAs(ended);
        assertThat(coverage.upcoming()).isNull();
        assertThat(coverage.paidUntil()).isEqualTo(LocalDate.of(2026, 10, 7));
    }

    @Test
    @DisplayName("first and last day of a period count as covered; no subscriptions -> all null")
    void boundariesAndEmpty() {
        assertThat(SubscriptionCoverage.of(List.of(sub(1, "2026-10-10", "2026-11-09")), TODAY).current()).isNotNull();
        assertThat(SubscriptionCoverage.of(List.of(sub(1, "2026-09-11", "2026-10-10")), TODAY).upcoming()).isNull();

        SubscriptionCoverage none = SubscriptionCoverage.of(List.of(), TODAY);
        assertThat(none.current()).isNull();
        assertThat(none.upcoming()).isNull();
        assertThat(none.paidUntil()).isNull();
    }

    private static GymSubscription sub(long id, String start, String end) {
        return GymSubscription.builder().id(id).gymId(1L).planId(1L)
                .startDate(LocalDate.parse(start)).endDate(LocalDate.parse(end))
                .graceEndDate(LocalDate.parse(end).plusDays(7)).build();
    }
}
