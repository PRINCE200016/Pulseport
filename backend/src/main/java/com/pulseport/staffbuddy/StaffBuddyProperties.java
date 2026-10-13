package com.pulseport.staffbuddy;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code pulseport.ai.staff.*} (D38). Staff replies also count toward the platform cap
 * (pulseport.ai.global-daily-cap), so staff can never use up the members' replies beyond {@code dailyCap}.
 *
 * @param dailyLimit successful AI replies per staff user per day
 * @param dailyCap   successful AI replies per day for all staff together
 */
@ConfigurationProperties(prefix = "pulseport.ai.staff")
public record StaffBuddyProperties(Integer dailyLimit, Integer dailyCap) {
    public StaffBuddyProperties {
        if (dailyLimit == null) dailyLimit = 30;
        if (dailyCap == null) dailyCap = 60;
    }
}
