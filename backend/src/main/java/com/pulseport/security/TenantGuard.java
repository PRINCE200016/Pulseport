package com.pulseport.security;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.function.Function;

@Component
public class TenantGuard {

    public void checkGymScope(Long entityGymId) {
        Role role = TenantContext.getRole();
        if (role == null || role == Role.PLATFORM_ADMIN) {
            return;
        }

        Long userGymId = TenantContext.getGymId();
        if (userGymId == null || !Objects.equals(userGymId, entityGymId)) {
            // Out of scope -> NOT_FOUND (404), never FORBIDDEN (prevents cross-tenant ID enumeration)
            throw new BusinessException(ErrorCode.NOT_FOUND, "Resource not found");
        }
    }

    public void checkBranchScope(Long entityGymId, Long entityBranchId) {
        Role role = TenantContext.getRole();
        if (role == null || role == Role.PLATFORM_ADMIN) {
            return;
        }

        checkGymScope(entityGymId);

        if (role == Role.GYM_OWNER) {
            // Gym owner can access any branch belonging to their gym
            return;
        }

        Long userBranchId = TenantContext.getBranchId();
        if (userBranchId == null || !Objects.equals(userBranchId, entityBranchId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Resource not found");
        }
    }

    public <T> T check(T entity, Function<T, Long> gymIdExtractor) {
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Resource not found");
        }
        checkGymScope(gymIdExtractor.apply(entity));
        return entity;
    }

    public <T> T check(T entity, Function<T, Long> gymIdExtractor, Function<T, Long> branchIdExtractor) {
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Resource not found");
        }
        checkBranchScope(gymIdExtractor.apply(entity), branchIdExtractor.apply(entity));
        return entity;
    }
}
