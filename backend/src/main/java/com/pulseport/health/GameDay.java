package com.pulseport.health;

import java.time.LocalDate;

/** The facts of one logged day that XP and the game stats need (D87). */
public record GameDay(LocalDate date, Integer steps, Integer sleepMinutes, Short waterGlasses, Short mood) {}
