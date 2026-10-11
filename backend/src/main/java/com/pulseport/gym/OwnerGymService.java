package com.pulseport.gym;

import com.pulseport.audit.Audited;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.dto.GymProfileDto;
import com.pulseport.gym.dto.UpdateGymProfileRequest;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The Gym Owner's gym profile. The gym always comes from the caller's token. */
@Service
@RequiredArgsConstructor
public class OwnerGymService {

    private final GymRepository gymRepository;

    @Transactional(readOnly = true)
    public GymProfileDto get() {
        return GymProfileDto.from(ownGym());
    }

    @Transactional
    @Audited(action = "GYM_PROFILE_UPDATED", targetType = "GYM", targetId = "#result.id()", gymId = "#result.id()",
            details = "{name: #request.name(), city: #request.city()}")
    public GymProfileDto update(UpdateGymProfileRequest request) {
        Gym gym = ownGym();
        gym.setName(request.name().trim());
        gym.setOwnerName(request.ownerName().trim());
        gym.setEmail(request.email().trim().toLowerCase());
        gym.setPhone(request.phone());
        gym.setAddress(blankToNull(request.address()));
        gym.setCity(request.city().trim());
        gym.setState(request.state().trim());
        return GymProfileDto.from(gymRepository.save(gym));
    }

    private Gym ownGym() {
        Long gymId = TenantContext.getGymId();
        return (gymId == null ? java.util.Optional.<Gym>empty() : gymRepository.findById(gymId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
