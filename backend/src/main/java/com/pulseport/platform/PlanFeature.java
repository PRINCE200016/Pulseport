package com.pulseport.platform;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Phase 7 features a subscription plan can include (D48). Stored as codes in
 * subscription_plans.features; plans created before V21 include all of them.
 */
public enum PlanFeature {
    ENQUIRIES,
    SELF_CHECK_IN,
    FREEZE,
    PERSONAL_TRAINING,
    CLASSES,
    WORKOUT_PLANS,
    REFERRALS,
    STAFF_ATTENDANCE,
    MONEY_DASHBOARD,
    WHATSAPP_TOOLS,
    HEALTH_SYNC;

    public static List<String> allCodes() {
        return Arrays.stream(values()).map(Enum::name).toList();
    }

    /** Codes in declaration order; null or unknown codes are dropped. */
    public static List<PlanFeature> parse(Collection<String> codes) {
        if (codes == null) return List.of();
        return Arrays.stream(values()).filter(f -> codes.contains(f.name())).toList();
    }

    public static List<String> codes(Collection<PlanFeature> features) {
        if (features == null) return List.of();
        return features.stream().filter(Objects::nonNull).distinct().sorted().map(Enum::name).toList();
    }
}
