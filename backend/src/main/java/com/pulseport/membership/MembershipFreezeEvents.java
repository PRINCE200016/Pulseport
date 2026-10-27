package com.pulseport.membership;

import java.time.LocalDate;

/**
 * Published inside the freeze and unfreeze transactions (Round 1 #5, D67), so classes and personal
 * training react in the same transaction without the membership code depending on them.
 */
public final class MembershipFreezeEvents {

    private MembershipFreezeEvents() {}

    /** A freeze was saved: frozen from {@code startDate} to {@code endDate} inclusive. */
    public record Frozen(Long freezeId, Long gymId, Long memberId, LocalDate startDate, LocalDate endDate, int days) {}

    /** A freeze ended early or was cancelled: {@code unusedDays} from {@code firstFreeDay} on are given back. */
    public record Unfrozen(Long freezeId, Long gymId, Long memberId, LocalDate firstFreeDay, int unusedDays) {}
}
