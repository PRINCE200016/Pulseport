package com.pulseport.training;

import com.pulseport.membership.MembershipFreezeEvents;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Freeze effects on personal training (Round 1 #5, D67), in the freeze transaction. A freeze moves the
 * member's ACTIVE PT packages that end on or after its start by the frozen days: a package already
 * running moves its end only; one starting on or after the freeze start moves entirely. Packages that
 * ended before the freeze, and completed or cancelled ones, stay. Each move is recorded, so an early
 * unfreeze moves exactly those packages back by the unused days.
 */
@Component
@RequiredArgsConstructor
public class PtFreezeListener {

    private final MemberPtPackageRepository packageRepository;
    private final FreezePtShiftRepository shiftRepository;

    @EventListener
    public void onFrozen(MembershipFreezeEvents.Frozen frozen) {
        List<MemberPtPackage> packages = packageRepository.findActiveEndingFrom(frozen.gymId(), frozen.memberId(), frozen.startDate());
        for (MemberPtPackage p : packages) {
            boolean startMoved = !p.getStartDate().isBefore(frozen.startDate());
            if (startMoved) p.setStartDate(p.getStartDate().plusDays(frozen.days()));
            p.setEndDate(p.getEndDate().plusDays(frozen.days()));
            packageRepository.save(p);
            shiftRepository.save(FreezePtShift.builder().gymId(frozen.gymId()).freezeId(frozen.freezeId())
                    .memberPtPackageId(p.getId()).startMoved(startMoved).days(frozen.days()).build());
        }
    }

    @EventListener
    public void onUnfrozen(MembershipFreezeEvents.Unfrozen unfrozen) {
        if (unfrozen.unusedDays() <= 0) return;
        for (FreezePtShift shift : shiftRepository.findOfFreeze(unfrozen.gymId(), unfrozen.freezeId())) {
            MemberPtPackage p = packageRepository.findById(shift.getMemberPtPackageId()).orElse(null);
            if (p == null || p.getStatus() != MemberPtPackage.Status.ACTIVE) continue;
            int back = Math.min(unfrozen.unusedDays(), shift.getDays());
            if (shift.isStartMoved()) p.setStartDate(p.getStartDate().minusDays(back));
            p.setEndDate(p.getEndDate().minusDays(back));
            packageRepository.save(p);
        }
    }
}
