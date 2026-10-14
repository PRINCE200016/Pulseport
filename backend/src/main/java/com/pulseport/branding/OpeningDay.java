package com.pulseport.branding;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * One day of a gym's opening hours (stored as JSON in gym_pages.opening_hours). Times are "HH:mm"
 * in the gym's time zone; a 24-hour day is 00:00 to 23:59.
 *
 * @param day MON, TUE, WED, THU, FRI, SAT or SUN
 */
public record OpeningDay(
        @NotNull @Pattern(regexp = "MON|TUE|WED|THU|FRI|SAT|SUN", message = "Use MON to SUN") String day,
        boolean closed,
        @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]", message = "Use HH:mm") String opens,
        @Pattern(regexp = "([01][0-9]|2[0-3]):[0-5][0-9]", message = "Use HH:mm") String closes
) {}
