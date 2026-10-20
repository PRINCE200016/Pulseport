package com.pulseport.gym;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.platform.PlanFeature;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Phase 7 features included in a gym's current plan (D48). Gated services call
 * {@link #require(Long, PlanFeature)} first; a gym without the feature (or without a current
 * subscription) gets 403 FEATURE_NOT_IN_PLAN.
 */
@Component
@RequiredArgsConstructor
public class PlanFeatureGuard {

    private final GymRepository gymRepository;
    private final GymPlanLimits gymPlanLimits;

    @Transactional(readOnly = true)
    public List<PlanFeature> features(Gym gym) {
        return gymPlanLimits.currentPlan(gym).map(plan -> PlanFeature.parse(plan.getFeatures())).orElse(List.of());
    }

    @Transactional(readOnly = true)
    public boolean has(Long gymId, PlanFeature feature) {
        return gymId != null && gymRepository.findById(gymId).map(gym -> features(gym).contains(feature)).orElse(false);
    }

    public void require(Long gymId, PlanFeature feature) {
        if (!has(gymId, feature)) {
            throw new BusinessException(ErrorCode.FEATURE_NOT_IN_PLAN,
                    "This feature is not part of your gym's PulsePort plan. Contact PulsePort to upgrade.");
        }
    }
}
