package com.pulseport.health;

import java.util.EnumSet;
import java.util.Set;

/** What a workout session trained (D91). The first six are the strength parts the balance checks (D92). */
public enum BodyPart {
    CHEST, BACK, SHOULDERS, ARMS, LEGS, CORE, CARDIO, FLEXIBILITY;

    public static final Set<BodyPart> STRENGTH = EnumSet.of(CHEST, BACK, SHOULDERS, ARMS, LEGS, CORE);
    public static final Set<BodyPart> UPPER = EnumSet.of(CHEST, BACK, SHOULDERS, ARMS);
}
