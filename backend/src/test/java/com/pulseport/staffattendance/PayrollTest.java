package com.pulseport.staffattendance;

import com.pulseport.staffattendance.StaffAttendance.Status;
import com.pulseport.staffattendance.dto.StaffDtos.PayrollRow;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The D53 payroll rule. */
class PayrollTest {

    private static final YearMonth JUNE = YearMonth.of(2026, 6); // 30 days, 1 June 2026 is a Monday

    private static StaffMember staff(String salary, Integer weeklyOff) {
        return StaffMember.builder().id(1L).name("Asha").staffType(StaffMember.Type.RECEPTION).monthlySalary(new BigDecimal(salary))
                .weeklyOff(weeklyOff == null ? null : weeklyOff.shortValue()).build();
    }

    private static StaffAttendance day(int d, Status status) {
        return StaffAttendance.builder().staffId(1L).workDate(JUNE.atDay(d)).status(status).build();
    }

    @Test
    @DisplayName("a past month counts every day: present, paid leave and half days are paid pro-rata, unpaid leave is not")
    void pastMonth() {
        PayrollRow row = Payroll.row(staff("30000", null), "Main", JUNE, LocalDate.of(2026, 7, 10),
                List.of(day(1, Status.PRESENT), day(2, Status.PRESENT), day(3, Status.HALF_DAY), day(4, Status.PAID_LEAVE),
                        day(5, Status.UNPAID_LEAVE)));
        assertThat(row.countedDays()).isEqualTo(30);
        assertThat(row.payableDays()).isEqualByComparingTo("3.5");
        assertThat(row.salaryDue()).isEqualByComparingTo("3500.00");
        assertThat(row.unmarked()).isEqualTo(25);
        assertThat(row.unpaidLeave()).isEqualTo(1);
    }

    @Test
    @DisplayName("weekly offs with no record are paid; the current month counts only up to today")
    void weeklyOffAndCurrentMonth() {
        // Up to Sunday 14 June: Sundays 7 and 14 are weekly offs (ISO 7)
        PayrollRow row = Payroll.row(staff("15000", 7), null, JUNE, LocalDate.of(2026, 6, 14), List.of(day(7, Status.PRESENT)));
        assertThat(row.countedDays()).isEqualTo(14);
        assertThat(row.weeklyOffs()).isEqualTo(1);
        assertThat(row.present()).isEqualTo(1);
        assertThat(row.payableDays()).isEqualByComparingTo("2");
        assertThat(row.salaryDue()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("salary due never exceeds the salary; hours add up from check-in and check-out; a future month counts nothing")
    void capsAndHours() {
        List<StaffAttendance> all = new java.util.ArrayList<>();
        for (int d = 1; d <= 30; d++) all.add(day(d, Status.PRESENT));
        Instant in = Instant.parse("2026-06-01T03:30:00Z");
        all.set(0, StaffAttendance.builder().staffId(1L).workDate(JUNE.atDay(1)).status(Status.PRESENT).checkIn(in)
                .checkOut(in.plusSeconds(9 * 3600 + 15 * 60)).build());
        PayrollRow row = Payroll.row(staff("20000", 7), null, JUNE, LocalDate.of(2026, 8, 1), all);
        assertThat(row.salaryDue()).isEqualByComparingTo("20000.00");
        assertThat(row.hours()).isEqualByComparingTo("9.3");

        PayrollRow future = Payroll.row(staff("20000", null), null, YearMonth.of(2026, 9), LocalDate.of(2026, 8, 1), List.of());
        assertThat(future.countedDays()).isZero();
        assertThat(future.salaryDue()).isEqualByComparingTo("0");
    }
}
