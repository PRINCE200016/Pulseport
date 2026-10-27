package com.pulseport.gym;

import com.pulseport.audit.Audited;
import com.pulseport.common.BusinessException;
import com.pulseport.common.CodeGenerator;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.dto.BranchDto;
import com.pulseport.gym.dto.BranchLocationRequest;
import com.pulseport.gym.dto.BranchRequest;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Branches of the caller's gym. Lists rely on the Hibernate tenant filter; single branches go
 * through {@link TenantGuard}, so a branch outside the caller's scope is 404.
 * <ul>
 *   <li>Creating or reactivating a branch needs room under the plan's max_branches (BR-09),
 *       checked with the gym row locked.</li>
 *   <li>Deactivating a branch locks out its Branch Admins and Members on their next request
 *       (BRANCH_INACTIVE, BR-13).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class BranchService {

    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;
    private final GymPlanLimits gymPlanLimits;
    private final CodeGenerator codeGenerator;
    private final TenantGuard tenantGuard;
    private final AccountStateCache accountStateCache;

    @Transactional(readOnly = true)
    public PageResponse<BranchDto> list(BranchStatus status, Pageable pageable) {
        Page<Branch> page = status == null ? branchRepository.findAll(pageable) : branchRepository.findByStatus(status, pageable);
        return PageResponse.from(page, page.getContent().stream().map(BranchDto::from).toList());
    }

    @Transactional(readOnly = true)
    public BranchDto get(Long id) {
        return BranchDto.from(scopedBranch(id));
    }

    @Transactional
    @Audited(action = "BRANCH_CREATED", targetType = "BRANCH", targetId = "#result.id()", gymId = "#result.gymId()",
            details = "{branchCode: #result.branchCode(), name: #result.name()}")
    public BranchDto create(BranchRequest request) {
        Gym gym = lockOwnGym();
        gymPlanLimits.requireRoomForActiveBranch(gym);
        Branch branch = Branch.builder()
                .gymId(gym.getId())
                .branchCode(codeGenerator.nextBranchCode(gym.getId(), gym.getGymCode()))
                .name(request.name().trim())
                .address(OwnerGymService.blankToNull(request.address()))
                .city(request.city().trim())
                .phone(OwnerGymService.blankToNull(request.phone()))
                .status(BranchStatus.ACTIVE)
                .memberQrToken(MemberQrTokens.newToken())
                .build();
        return BranchDto.from(branchRepository.save(branch));
    }

    @Transactional
    @Audited(action = "BRANCH_UPDATED", targetType = "BRANCH", targetId = "#id", gymId = "#result.gymId()",
            details = "{name: #request.name(), city: #request.city()}")
    public BranchDto update(Long id, BranchRequest request) {
        Branch branch = scopedBranch(id);
        branch.setName(request.name().trim());
        branch.setAddress(OwnerGymService.blankToNull(request.address()));
        branch.setCity(request.city().trim());
        branch.setPhone(OwnerGymService.blankToNull(request.phone()));
        return BranchDto.from(branchRepository.save(branch));
    }

    @Transactional
    @Audited(action = "BRANCH_STATUS_CHANGED", targetType = "BRANCH", targetId = "#id", gymId = "#result.gymId()",
            details = "{status: #status.name()}")
    public BranchDto changeStatus(Long id, BranchStatus status) {
        Gym gym = lockOwnGym();
        Branch branch = scopedBranch(id);
        if (branch.getStatus() == status) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Branch is already " + status);
        }
        if (status == BranchStatus.ACTIVE) {
            gymPlanLimits.requireRoomForActiveBranch(gym);
        }
        branch.setStatus(status);
        Branch saved = branchRepository.save(branch);
        accountStateCache.evictBranch(saved.getId());
        return BranchDto.from(saved);
    }

    @Transactional
    @Audited(action = "BRANCH_SETTINGS_UPDATED", targetType = "BRANCH", targetId = "#id", gymId = "#result.gymId()",
            details = "{attendanceEnabled: #attendanceEnabled}")
    public BranchDto updateSettings(Long id, Boolean attendanceEnabled) {
        Branch branch = scopedBranch(id);
        branch.setAttendanceEnabled(attendanceEnabled);
        return BranchDto.from(branchRepository.save(branch));
    }

    /**
     * Sets or clears the branch location for directions (D52). Coordinates win; without them the
     * coordinates written in a pasted Google Maps link are used, and a short link is kept as a link.
     * Also the punch-in geofence (D69): only with coordinates, so clearing them turns it off.
     */
    @Transactional
    @Audited(action = "BRANCH_LOCATION_UPDATED", targetType = "BRANCH", targetId = "#id", gymId = "#result.gymId()",
            details = "{hasCoordinates: #result.latitude() != null, hasMapLink: #result.mapUrl() != null, "
                    + "geofenceEnabled: #result.geofenceEnabled(), geofenceRadiusM: #result.geofenceRadiusM()}")
    public BranchDto updateLocation(Long id, BranchLocationRequest request) {
        Branch branch = scopedBranch(id);
        String mapUrl = OwnerGymService.blankToNull(request.mapUrl());
        BigDecimal latitude = request.latitude();
        BigDecimal longitude = request.longitude();
        if (latitude == null) {
            BigDecimal[] fromLink = MapLinks.coordinates(mapUrl).orElse(null);
            if (fromLink != null) {
                latitude = fromLink[0];
                longitude = fromLink[1];
            }
        }
        branch.setLatitude(latitude == null ? null : latitude.setScale(6, RoundingMode.HALF_UP));
        branch.setLongitude(longitude == null ? null : longitude.setScale(6, RoundingMode.HALF_UP));
        branch.setMapUrl(mapUrl == null ? null : mapUrl.trim());
        if (request.geofenceRadiusM() != null) {
            branch.setGeofenceRadiusM(request.geofenceRadiusM());
        }
        if (latitude == null) {
            // No coordinates, no geofence: punch-in works as before (D69)
            if (Boolean.TRUE.equals(request.geofenceEnabled())) {
                throw new BusinessException(ErrorCode.BRANCH_LOCATION_MISSING,
                        "Set the branch location (Use my current location) before turning on the punch-in area");
            }
            branch.setGeofenceEnabled(false);
        } else if (request.geofenceEnabled() != null) {
            branch.setGeofenceEnabled(request.geofenceEnabled());
        }
        return BranchDto.from(branchRepository.save(branch));
    }

    /**
     * The branch if the caller may see it: any branch of their gym for a Gym Owner, only their own
     * branch for a Branch Admin. Otherwise 404, never 403 (no cross-tenant id probing).
     */
    @Transactional(readOnly = true)
    public Branch scopedBranch(Long id) {
        Branch branch = branchRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Branch not found"));
        tenantGuard.checkBranchScope(branch.getGymId(), branch.getId());
        return branch;
    }

    private Gym lockOwnGym() {
        Long gymId = TenantContext.getGymId();
        return (gymId == null ? Optional.<Gym>empty() : gymRepository.findByIdForUpdate(gymId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
    }
}
