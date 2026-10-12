package com.pulseport.buddy;

/** When a Buddy template message is used (spec 7.x buddy_message_templates, 10.2). */
public enum BuddyCategory {
    /** Short reaction after a log. */
    LOG_REACTION,
    /** Home greeting before the member has logged today; conditions look at yesterday. */
    MORNING,
    /** After more than 7 days without a log. */
    COMEBACK,
    /** A log that reached a streak milestone. */
    STREAK,
    /** A log that reached a daily goal. */
    GOAL_HIT,
    /** The AI chat's daily limit is used up. */
    LIMIT_REACHED
}
