package com.pulseport.member;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.security.Role;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Loads a member for staff endpoints: any member of the gym for the Gym Owner, only members of
 * their own branch for a Branch Admin (D5). Anything else, including a non-member id or an anonymised
 * member (M6.2: deleted on request, kept only for payment records), is 404.
 */
@Component
@RequiredArgsConstructor
public class ScopedMembers {

    private final UserRepository userRepository;
    private final TenantGuard tenantGuard;

    public User require(Long memberId) {
        User member = userRepository.findById(memberId).orElse(null);
        if (member == null || member.getRole() != Role.MEMBER || member.getAnonymizedAt() != null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Member not found");
        }
        tenantGuard.checkBranchScope(member.getGymId(), member.getBranchId());
        return member;
    }
}
