package com.pulseport.health.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The member's level, XP and stats (D87). Level n starts at 50·n·(n−1) XP: levelStartXp is the start of
 * the current level and nextLevelXp the start of the next one. weekXp is the current week (Monday start)
 * and todayXp today, both in the gym timezone. streakDays counts consecutive days with any XP, ending
 * today (or yesterday while today has none yet). Stats are 0-100 over the last 30 days.
 */
@Schema(name = "MemberGameDto")
public record GameDto(int level, int xp, int levelStartXp, int nextLevelXp, int weekXp, int todayXp, int streakDays,
                      Stats stats) {

    /**
     * strength: plan workouts ticked / planned; stamina: average steps / step goal; consistency: visit days
     * × 5 (20 visit days = 100); recovery: average sleep / sleep goal; hydration: average water / water goal.
     * Averages count logged days only (D32). Each 0-100; 0 without data or goal.
     */
    @Schema(name = "MemberGameStats")
    public record Stats(int strength, int stamina, int consistency, int recovery, int hydration) {}
}
