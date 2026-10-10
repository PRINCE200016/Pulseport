package com.pulseport.gym;

import com.pulseport.platform.BillingCycle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubscriptionPeriodTest {

    @ParameterizedTest(name = "{1} from {0} -> ends {2}, grace ends {3}")
    @CsvSource({
            "2026-10-10, MONTHLY, 2026-11-09, 2026-11-16",
            "2026-10-01, MONTHLY, 2026-10-31, 2026-11-07",
            "2026-12-15, MONTHLY, 2027-01-14, 2027-01-21",
            // Month-end start: plusMonths clamps Jan 31 to Feb 28, so the period ends Feb 27 (D11 as written)
            "2027-01-31, MONTHLY, 2027-02-27, 2027-03-06",
            "2026-10-10, YEARLY,  2027-10-09, 2027-10-16",
            // Leap day start: plusYears clamps to Feb 28
            "2028-02-29, YEARLY,  2029-02-27, 2029-03-06"
    })
    @DisplayName("D11 end and grace-end dates with 7 grace days")
    void periods(LocalDate start, BillingCycle cycle, LocalDate end, LocalDate graceEnd) {
        SubscriptionPeriod period = SubscriptionPeriod.of(start, cycle, 7);
        assertThat(period.startDate()).isEqualTo(start);
        assertThat(period.endDate()).isEqualTo(end);
        assertThat(period.graceEndDate()).isEqualTo(graceEnd);
    }

    @Test
    @DisplayName("zero grace days: grace ends on the end date")
    void zeroGrace() {
        SubscriptionPeriod period = SubscriptionPeriod.of(LocalDate.of(2026, 10, 10), BillingCycle.MONTHLY, 0);
        assertThat(period.graceEndDate()).isEqualTo(period.endDate());
    }

    @Test
    @DisplayName("invalid input is rejected")
    void invalidInput() {
        assertThatThrownBy(() -> SubscriptionPeriod.of(null, BillingCycle.MONTHLY, 7)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SubscriptionPeriod.of(LocalDate.now(), null, 7)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SubscriptionPeriod.of(LocalDate.now(), BillingCycle.MONTHLY, -1)).isInstanceOf(IllegalArgumentException.class);
    }
}
