package com.pulseport.member;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Filter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Health profile, goals, streaks, consents and Buddy settings of a member; one row per member
 * (spec 7.4). gym_id and branch_id are copied from the user for tenant filtering and must be
 * updated together with the user when a member is transferred.
 */
@Entity
@Table(name = "member_profiles")
@Filter(name = "tenantFilter", condition = "gym_id = :gymId")
@Filter(name = "branchFilter", condition = "branch_id = :branchId")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberProfile {

    /** Same as users.id of the member. */
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "gym_id", nullable = false)
    private Long gymId;

    @Column(name = "branch_id", nullable = false)
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", length = 10)
    private Gender gender;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "height_cm", precision = 5, scale = 1)
    private BigDecimal heightCm;

    @Enumerated(EnumType.STRING)
    @Column(name = "fitness_goal", length = 16)
    private FitnessGoal fitnessGoal;

    @Column(name = "step_goal", nullable = false)
    @Builder.Default
    private Integer stepGoal = 8000;

    @Column(name = "sleep_goal_minutes", nullable = false)
    @Builder.Default
    private Integer sleepGoalMinutes = 450;

    @Column(name = "water_goal", nullable = false)
    @Builder.Default
    private Integer waterGoal = 8;

    @Column(name = "current_streak", nullable = false)
    @Builder.Default
    private Integer currentStreak = 0;

    @Column(name = "longest_streak", nullable = false)
    @Builder.Default
    private Integer longestStreak = 0;

    @Column(name = "emergency_contact", length = 15)
    private String emergencyContact;

    @Column(name = "health_data_consent", nullable = false)
    @Builder.Default
    private Boolean healthDataConsent = false;

    @Column(name = "consent_at")
    private Instant consentAt;

    @Column(name = "ai_buddy_enabled", nullable = false)
    @Builder.Default
    private Boolean aiBuddyEnabled = false;

    @Column(name = "ai_consent_at")
    private Instant aiConsentAt;

    /** The member gets Pulsy's weekly and monthly reports by email (D97); on by default. */
    @Column(name = "report_email_enabled", nullable = false)
    @Builder.Default
    private Boolean reportEmailEnabled = true;

    @Column(name = "buddy_name", nullable = false, length = 30)
    @Builder.Default
    private String buddyName = "Pulsy";

    @Enumerated(EnumType.STRING)
    @Column(name = "buddy_language", nullable = false, length = 12)
    @Builder.Default
    private BuddyLanguage buddyLanguage = BuddyLanguage.ENGLISH;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;

    public BuddyLanguage getBuddyLanguage() {
        return buddyLanguage == null || buddyLanguage == BuddyLanguage.HINGLISH ? BuddyLanguage.ENGLISH : buddyLanguage;
    }

    public void setBuddyLanguage(BuddyLanguage buddyLanguage) {
        this.buddyLanguage = (buddyLanguage == null || buddyLanguage == BuddyLanguage.HINGLISH) ? BuddyLanguage.ENGLISH : buddyLanguage;
    }
}
