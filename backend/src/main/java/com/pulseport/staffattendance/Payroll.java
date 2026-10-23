package com.pulseport.staffattendance;

import com.pulseport.staffattendance.dto.StaffDtos.PayrollRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The monthly payroll rule (M7.9, D53). Days are counted from the 1st to the month end, or to today
 * in the current month. Payable days are present days, paid leave, half days at one half and the
 * staff member's weekly off on days with no record; salary due is the monthly salary times payable
 * days over the days in the month, rounded to paise and never more than the salary.
 */
final class Payroll {

    private static final BigDecimal HALF = new BigDecimal("0.5");
    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);

    private Payroll() {}

    static PayrollRow row(StaffMember staff, String branchName, YearMonth month, LocalDate today, Collection<StaffAttendance> records) {
        Map<LocalDate, StaffAttendance> byDay = records.stream()
                .collect(Collectors.toMap(StaffAttendance::getWorkDate, Function.identity(), (a, b) -> a));
        LocalDate last = YearMonth.from(today).equals(month) ? today : month.atEndOfMonth();
        int counted = month.isAfter(YearMonth.from(today)) ? 0 : last.getDayOfMonth();
        int present = 0, half = 0, paid = 0, unpaid = 0, offs = 0, unmarked = 0;
        long seconds = 0;
        for (int d = 1; d <= counted; d++) {
            LocalDate day = month.atDay(d);
            StaffAttendance a = byDay.get(day);
            if (a == null) {
                if (staff.getWeeklyOff() != null && day.getDayOfWeek().getValue() == staff.getWeeklyOff()) offs++;
                else unmarked++;
                continue;
            }
            switch (a.getStatus()) {
                case PRESENT -> present++;
                case HALF_DAY -> half++;
                case PAID_LEAVE -> paid++;
                case UNPAID_LEAVE -> unpaid++;
            }
            seconds += seconds(a);
        }
        BigDecimal payable = BigDecimal.valueOf(present + paid + offs).add(HALF.multiply(BigDecimal.valueOf(half)));
        BigDecimal salary = staff.getMonthlySalary() == null ? BigDecimal.ZERO : staff.getMonthlySalary();
        BigDecimal due = salary.multiply(payable).divide(BigDecimal.valueOf(month.lengthOfMonth()), 2, RoundingMode.HALF_UP).min(salary);
        return new PayrollRow(staff.getId(), staff.getName(), staff.getStaffType().name(), branchName, Boolean.TRUE.equals(staff.getActive()),
                salary, month.lengthOfMonth(), counted, present, half, paid, unpaid, offs, unmarked, payable.setScale(1, RoundingMode.HALF_UP),
                hours(seconds), due);
    }

    /** Worked seconds of a day with both times, else 0. */
    static long seconds(StaffAttendance a) {
        return a.getCheckIn() == null || a.getCheckOut() == null ? 0 : Duration.between(a.getCheckIn(), a.getCheckOut()).getSeconds();
    }

    static BigDecimal hours(long seconds) {
        return BigDecimal.valueOf(seconds).divide(SECONDS_PER_HOUR, 1, RoundingMode.HALF_UP);
    }
}
