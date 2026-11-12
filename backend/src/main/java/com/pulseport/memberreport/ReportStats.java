package com.pulseport.memberreport;

import com.pulseport.health.BodyPart;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/**
 * The numbers of a member report (D97), stored as JSON. Averages count logged days only and are null
 * without any; goals are the member's goals when the report was made. restDays: days with neither a
 * visit nor a logged workout. workouts.missed: strength parts not trained in the period (D92).
 */
@Schema(name = "MemberReportStats")
public record ReportStats(int daysInPeriod, int visitDays, int previousVisitDays, int longestVisitStreak, int restDays,
                          Steps steps, Sleep sleep, Water water, Weight weight, Mood mood, Workouts workouts, Xp xp) {

    @Schema(name = "MemberReportSteps")
    public record Steps(Integer avg, int goal, int goalDays, int loggedDays) {}

    @Schema(name = "MemberReportSleep")
    public record Sleep(Integer avgMinutes, int goalMinutes, int loggedDays) {}

    @Schema(name = "MemberReportWater")
    public record Water(BigDecimal avgGlasses, int goal, int loggedDays) {}

    @Schema(name = "MemberReportWeight")
    public record Weight(BigDecimal start, BigDecimal end, BigDecimal change) {}

    @Schema(name = "MemberReportMood")
    public record Mood(BigDecimal avg, int loggedDays) {}

    @Schema(name = "MemberReportWorkouts")
    public record Workouts(int sessions, int minutes, BigDecimal avgEffort, List<PartCount> parts, List<BodyPart> missed) {}

    @Schema(name = "MemberReportPartCount")
    public record PartCount(BodyPart bodyPart, int sessions) {}

    @Schema(name = "MemberReportXp")
    public record Xp(int earned, int levelStart, int levelEnd) {}

    /** True when the member did nothing that the report counts (no visit, log, weight or workout). */
    public boolean empty() {
        return visitDays == 0 && workouts.sessions() == 0 && steps.loggedDays() == 0 && sleep.loggedDays() == 0
                && water.loggedDays() == 0 && mood.loggedDays() == 0 && weight.end() == null;
    }
}
