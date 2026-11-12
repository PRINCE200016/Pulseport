package com.pulseport.memberreport;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;

/** The span of a member report (D97): a week Monday to Sunday or a calendar month, in the gym's time zone. */
public enum ReportPeriod {
    WEEK, MONTH;

    /** The first day of the period that ended before {@code today}'s period began. */
    public LocalDate previousStart(LocalDate today) {
        return this == WEEK ? today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
                : YearMonth.from(today).minusMonths(1).atDay(1);
    }

    public LocalDate end(LocalDate start) {
        return this == WEEK ? start.plusDays(6) : YearMonth.from(start).atEndOfMonth();
    }

    /** The period before the one starting on {@code start}. */
    public LocalDate before(LocalDate start) {
        return this == WEEK ? start.minusWeeks(1) : start.minusMonths(1);
    }

    /** Days since the current period began (0 on Monday or the 1st): the job makes reports on days 0 to 2. */
    public int dayOfPeriod(LocalDate today) {
        return this == WEEK ? today.getDayOfWeek().getValue() - 1 : today.getDayOfMonth() - 1;
    }
}
