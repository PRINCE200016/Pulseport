package com.pulseport.gym;

import com.pulseport.audit.Audited;
import com.pulseport.auth.TemporaryPasswords;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.SortGuard;
import com.pulseport.gym.dto.BranchAdminDto;
import com.pulseport.gym.dto.BranchAdminStatusRequest;
import com.pulseport.gym.dto.CreateBranchAdminRequest;
import com.pulseport.gym.dto.UpdateBranchAdminRequest;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.RefreshTokenService;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Branch Admin accounts of the caller's gym (Gym Owner).
 * <ul>
 *   <li>New admins and password resets get a temporary password by email (after commit) and must
 *       change it at sign-in. The password is never returned, logged or audited.</li>
 *   <li>Disabling, moving to another branch or resetting the password revokes all refresh tokens
 *       and takes effect on the admin's next request ({@link AccountStateCache}).</li>
 *   <li>Lists rely on the Hibernate tenant filter; single admins go through {@link TenantGuard},
 *       so another gym's admin is 404.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class BranchAdminService {

    /** Sortable fields of the admin list; never sensitive ones such as passwordHash. */
    static final Set<String> SORTABLE = Set.of("id", "fullName", "email", "status", "branchId", "createdAt", "lastLoginAt");

    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final GymRepository gymRepository;
    private final BranchService branchService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final AccountStateCache accountStateCache;
    private final TenantGuard tenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<BranchAdminDto> list(Long branchId, BranchAdminStatusRequest.Status status, Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> cb.equal(root.get("role"), Role.BRANCH_ADMIN);
        if (branchId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("branchId"), branchId));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status.name()));
        }
        Page<User> page = userRepository.findAll(spec, SortGuard.allow(pageable, SORTABLE));
        Map<Long, Branch> branches = branchesOf(page.getContent());
        return PageResponse.from(page, page.getContent().stream()
                .map(u -> BranchAdminDto.from(u, branches.get(u.getBranchId()))).toList());
    }

    @Transactional(readOnly = true)
    public BranchAdminDto get(Long id) {
        User admin = scopedAdmin(id);
        return BranchAdminDto.from(admin, branchRepository.findById(admin.getBranchId()).orElse(null));
    }

    @Transactional
    @Audited(action = "BRANCH_ADMIN_CREATED", targetType = "USER", targetId = "#result.id()", gymId = "#result.gymId()",
            details = "{branchId: #result.branchId(), email: #result.email(), staffCode: #result.staffCode()}")
    public BranchAdminDto create(CreateBranchAdminRequest request) {
        Branch branch = activeBranch(request.branchId());
        String email = request.email() == null || request.email().isBlank() ? null : request.email().trim().toLowerCase();
        if (email != null && userRepository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }
        String temporaryPassword = TemporaryPasswords.generate();
        User admin = User.builder()
                .role(Role.BRANCH_ADMIN)
                .gymId(branch.getGymId())
                .branchId(branch.getId())
                .fullName(request.fullName().trim())
                .email(email)
                .staffCode(nextStaffCode(branch))
                .phone(OwnerGymService.blankToNull(request.phone()))
                .passwordHash(passwordEncoder.encode(temporaryPassword))
                .status("ACTIVE")
                .mustChangePassword(true)
                .approvedBy(TenantContext.getUserId())
                .approvedAt(Instant.now(clock))
                .build();
        try {
            admin = userRepository.saveAndFlush(admin);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with another account using the same email (unique index on LOWER(email))
            throw duplicateEmail();
        }
        publishCredentials(admin, branch, temporaryPassword, false);
        return BranchAdminDto.withPassword(admin, branch, temporaryPassword);
    }

    @Transactional
    @Audited(action = "BRANCH_ADMIN_UPDATED", targetType = "USER", targetId = "#id", gymId = "#result.gymId()",
            details = "{branchId: #request.branchId(), fullName: #request.fullName()}")
    public BranchAdminDto update(Long id, UpdateBranchAdminRequest request) {
        User admin = scopedAdmin(id);
        Branch branch = Objects.equals(admin.getBranchId(), request.branchId())
                ? branchService.scopedBranch(request.branchId())
                : activeBranch(request.branchId());
        boolean moved = !Objects.equals(admin.getBranchId(), branch.getId());
        admin.setFullName(request.fullName().trim());
        admin.setPhone(OwnerGymService.blankToNull(request.phone()));
        admin.setBranchId(branch.getId());
        User saved = userRepository.save(admin);
        if (moved) {
            // Tokens carry the branch id: sign the admin out so the next sign-in gets the new branch
            signOutEverywhere(saved);
        }
        return BranchAdminDto.from(saved, branch);
    }

    @Transactional
    @Audited(action = "BRANCH_ADMIN_STATUS_CHANGED", targetType = "USER", targetId = "#id", gymId = "#result.gymId()",
            details = "{status: #status.name()}")
    public BranchAdminDto changeStatus(Long id, BranchAdminStatusRequest.Status status) {
        User admin = scopedAdmin(id);
        if (status.name().equalsIgnoreCase(admin.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Branch Admin is already " + status);
        }
        admin.setStatus(status.name());
        User saved = userRepository.save(admin);
        if (status == BranchAdminStatusRequest.Status.INACTIVE) {
            signOutEverywhere(saved);
        } else {
            accountStateCache.evictUser(saved.getId());
        }
        return BranchAdminDto.from(saved, branchRepository.findById(saved.getBranchId()).orElse(null));
    }

    @Transactional
    @Audited(action = "BRANCH_ADMIN_PASSWORD_RESET", targetType = "USER", targetId = "#id", gymId = "#result.gymId()")
    public BranchAdminDto resetPassword(Long id) {
        User admin = scopedAdmin(id);
        if (!"ACTIVE".equalsIgnoreCase(admin.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Enable the Branch Admin before resetting the password");
        }
        String temporaryPassword = TemporaryPasswords.generate();
        admin.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        admin.setMustChangePassword(true);
        User saved = userRepository.save(admin);
        signOutEverywhere(saved);
        Branch branch = branchRepository.findById(saved.getBranchId()).orElse(null);
        publishCredentials(saved, branch, temporaryPassword, true);
        return BranchAdminDto.withPassword(saved, branch, temporaryPassword);
    }

    private User scopedAdmin(Long id) {
        User user = userRepository.findById(id).orElse(null);
        if (user == null || user.getRole() != Role.BRANCH_ADMIN) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Branch Admin not found");
        }
        tenantGuard.checkGymScope(user.getGymId());
        return user;
    }

    /** A branch of the caller's gym (404 otherwise) that is ACTIVE (400 otherwise). */
    private Branch activeBranch(Long branchId) {
        Branch branch = branchService.scopedBranch(branchId);
        if (branch.getStatus() != BranchStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Branch is inactive",
                    List.of(new ApiResponse.FieldErrorItem("branchId", "Choose an active branch")));
        }
        return branch;
    }

    private void signOutEverywhere(User user) {
        refreshTokenService.revokeAllForUser(user.getId());
        accountStateCache.evictUser(user.getId());
    }

    /**
     * The next staff ID of the branch (D80): its code, -M and the next free number. Numbers are never
     * reused, and an admin who moves branch keeps their ID. Branches without a code fall back to B + id.
     */
    private String nextStaffCode(Branch branch) {
        String prefix = (branch.getBranchCode() != null ? branch.getBranchCode() : "B" + branch.getId()).toUpperCase() + "-M";
        int next = userRepository.findStaffCodesLike(prefix + "%").stream()
                .map(c -> c.substring(prefix.length()))
                .filter(n -> n.matches("\\d{1,6}"))
                .mapToInt(Integer::parseInt).max().orElse(0) + 1;
        return prefix + next;
    }

    private void publishCredentials(User admin, Branch branch, String temporaryPassword, boolean reset) {
        if (admin.getEmail() == null) return;
        String gymName = gymRepository.findById(admin.getGymId()).map(Gym::getName).orElse("your gym");
        events.publishEvent(new BranchAdminCredentialsEvents.CredentialsIssued(admin.getEmail(), admin.getFullName(),
                gymName, branch != null ? branch.getName() : "", temporaryPassword, reset));
    }

    private Map<Long, Branch> branchesOf(List<User> users) {
        List<Long> ids = users.stream().map(User::getBranchId).filter(Objects::nonNull).distinct().toList();
        return branchRepository.findAllById(ids).stream().collect(Collectors.toMap(Branch::getId, Function.identity()));
    }

    private static BusinessException duplicateEmail() {
        return new BusinessException(ErrorCode.DUPLICATE, "An account with this email already exists",
                List.of(new ApiResponse.FieldErrorItem("email", "Email is already registered")));
    }
}
