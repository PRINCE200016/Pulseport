package com.pulseport.health;

import java.time.LocalDate;

/** The facts of one logged day that streaks and badges need. */
public record LoggedDay(LocalDate date, Integer steps, Integer sleepMinutes) {}
