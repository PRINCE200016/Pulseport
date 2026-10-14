package com.pulseport.datarights;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.datarights.dto.DeletionRequestDto;
import com.pulseport.datarights.dto.MyDeletionRequestDto;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.Gym;
import com.pulseport.member.ScopedMembers;
import com.pulseport.notification.EmailService;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.security.AccountStateCache;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Account deletion requests (spec 12.1, M6.2). A member asks; the Gym Owner or the Branch Admin of
 * the member's current branch (D5) approves or rejects.
 *
 * <p>Approval anonymises the member in one transaction: every health log, workout, weight, badge,
 * visit, Buddy chat, recap, usage row, notification, session and password link is deleted; the
 * profile keeps only default goals with consents off; the account keeps its id and member code but
 * gets a placeholder name and email, no phone, a password that can never match, status INACTIVE
 * and anonymized_at. Memberships stay (the gym's payment records) and so does the transfer history;
 * both reference only the anonymised account. An anonymised member is gone from staff screens
 * (404, not listed) and cannot be reactivated. The confirmation email goes to the old address
 * after commit; it is not stored anywhere.</p>
 */
@Service
@RequiredArgsConstructor
public class AccountDeletionService {

    public static final String DELETED_NAME = "Deleted member";
    /** Stored instead of a password hash: never matches any password. */
    public static final String NO_PASSWORD = "!account-deleted";
    private static final String TARGET = "ACCOUNT_DELETION_REQUEST";

    /** Member-owned tables cleared on approval, with the column that holds the member's id. */
    static final Map<String, String> MEMBER_DATA = new java.util.LinkedHashMap<>();

    static {
        MEMBER_DATA.put("daily_health_logs", "member_id");
        MEMBER_DATA.put("workout_logs", "member_id");
        MEMBER_DATA.put("weight_logs", "member_id");
        MEMBER_DATA.put("member_badges", "member_id");
        MEMBER_DATA.put("attendance", "member_id");
        MEMBER_DATA.put("ai_messages", "member_id");
        MEMBER_DATA.put("ai_weekly_recaps", "member_id");
        MEMBER_DATA.put("ai_usage_daily", "member_id");
        MEMBER_DATA.put("notifications", "user_id");
        MEMBER_DATA.put("refresh_tokens", "user_id");
        MEMBER_DATA.put("set_password_tokens", "user_id");
    }

    private final AccountDeletionRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final ScopedMembers scopedMembers;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final AccountStateCache accountStateCache;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    // ---- Member ----------------------------------------------------------------------------

    /** The member's latest request, or null if they never asked. */
    @Transactional(readOnly = true)
    public MyDeletionRequestDto mine() {
        return requestRepository.findFirstByMemberIdOrderByRequestedAtDescIdDesc(TenantContext.getUserId())
                .map(MyDeletionRequestDto::from).orElse(null);
    }

    /** @throws BusinessException DUPLICATE (409) if a request is already pending */
    @Transactional
    public MyDeletionRequestDto request(String reason) {
        User member = userRepository.findById(TenantContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Member not found"));
        if (requestRepository.existsByMemberIdAndStatus(member.getId(), DeletionRequestStatus.PENDING)) {
            throw new BusinessException(ErrorCode.DUPLICATE, "Your deletion request is already pending");
        }
        AccountDeletionRequest saved;
        try {
            saved = requestRepository.saveAndFlush(AccountDeletionRequest.builder()
                    .gymId(member.getGymId())
                    .memberId(member.getId())
                    .reason(reason == null || reason.isBlank() ? null : reason.trim())
                    .requestedAt(Instant.now(clock))
                    .build());
        } catch (DataIntegrityViolationException concurrentRequest) {
            throw new BusinessException(ErrorCode.DUPLICATE, "Your deletion request is already pending");
        }
        notificationService.notifyBranchStaff(member.getGymId(), member.getBranchId(), NotificationType.ACCOUNT_DELETION_REQUESTED,
                "Account deletion requested",
                "Member " + codeOf(member) + " asked for their account to be deleted. Review it under Deletion requests.",
                "ACCOUNT_DELETION_REQUESTED:" + saved.getId());
        return MyDeletionRequestDto.from(saved);
    }

    // ---- Staff -----------------------------------------------------------------------------

    /**
     * Requests newest first. Gym Owner: the gym, optionally one branch (another gym's branch is 404).
     * Branch Admin: members currently in their own branch, whatever branchId is passed.
     */
    @Transactional(readOnly = true)
    public PageResponse<DeletionRequestDto> list(DeletionRequestStatus status, Long branchId, Pageable pageable) {
        Long branchFilter = null;
        if (branchId != null && TenantContext.getRole() == Role.GYM_OWNER) {
            branchFilter = branchService.scopedBranch(branchId).getId();
        }
        Page<Object[]> page = requestRepository.search(status, branchFilter,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
        Set<Long> branchIds = page.getContent().stream().map(row -> ((User) row[1]).getBranchId()).collect(Collectors.toSet());
        Map<Long, String> branchNames = branchRepository.findAllById(branchIds).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getName));
        List<DeletionRequestDto> items = page.getContent().stream()
                .map(row -> toDto((AccountDeletionRequest) row[0], (User) row[1], branchNames::get))
                .toList();
        return PageResponse.from(page, items);
    }

    @Transactional
    @Audited(action = "MEMBER_DELETION_APPROVED", targetType = TARGET, targetId = "#id", gymId = "#result.gymId()",
            details = "{memberId: #result.memberId(), memberCode: #result.memberCode()}")
    public ProcessedRequest approve(Long id) {
        AccountDeletionRequest request = lockPending(id);
        User member = scopedMembers.require(request.getMemberId());
        String oldEmail = member.getEmail();
        String oldName = member.getFullName();
        String gymName = gymRepository.findById(member.getGymId()).map(Gym::getName).orElse("your gym");
        Instant now = Instant.now(clock);

        anonymise(member, now);

        request.setStatus(DeletionRequestStatus.DONE);
        request.setProcessedAt(now);
        request.setProcessedBy(TenantContext.getUserId());
        requestRepository.save(request);

        accountStateCache.evictUser(member.getId());
        afterCommit(() -> emailService.sendNotification(oldEmail, "Your account has been deleted",
                "Hello " + oldName + ",\n\nYour PulsePort account at " + gymName + " has been deleted as you asked. "
                        + "Your health logs, workouts, Buddy chats and personal details have been removed. "
                        + "The gym keeps only its membership payment records, without your name or contact details."));
        return new ProcessedRequest(request.getId(), member.getGymId(), member.getId(), member.getUserCode(),
                DeletionRequestStatus.DONE);
    }

    @Transactional
    @Audited(action = "MEMBER_DELETION_REJECTED", targetType = TARGET, targetId = "#id", gymId = "#result.gymId()",
            details = "{memberId: #result.memberId(), reason: #reason}")
    public ProcessedRequest reject(Long id, String reason) {
        AccountDeletionRequest request = lockPending(id);
        User member = scopedMembers.require(request.getMemberId());
        request.setStatus(DeletionRequestStatus.REJECTED);
        request.setProcessedAt(Instant.now(clock));
        request.setProcessedBy(TenantContext.getUserId());
        request.setRejectionReason(reason.trim());
        requestRepository.save(request);
        notificationService.notify(member, NotificationType.ACCOUNT_DELETION_REJECTED, "Deletion request not approved",
                "Your request to delete your account was not approved. Reason: " + reason.trim(),
                "ACCOUNT_DELETION_REJECTED:" + request.getId(), true);
        return new ProcessedRequest(request.getId(), member.getGymId(), member.getId(), member.getUserCode(),
                DeletionRequestStatus.REJECTED);
    }

    /** Result of a decision; also the audit context (no personal data). */
    public record ProcessedRequest(Long id, Long gymId, Long memberId, String memberCode, DeletionRequestStatus status) {}

    // ---- Internals -------------------------------------------------------------------------

    private AccountDeletionRequest lockPending(Long id) {
        AccountDeletionRequest request = requestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Deletion request not found"));
        // Scope first, so another tenant's request is 404 whatever its status
        scopedMembers.require(request.getMemberId());
        if (request.getStatus() != DeletionRequestStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "This request was already processed");
        }
        return request;
    }

    private void anonymise(User member, Instant now) {
        Long id = member.getId();
        jdbc.update("DELETE FROM password_reset_otps WHERE LOWER(email) = LOWER(?)", member.getEmail());
        MEMBER_DATA.forEach((table, column) -> jdbc.update("DELETE FROM " + table + " WHERE " + column + " = ?", id));
        jdbc.update("""
                UPDATE member_profiles SET gender = NULL, date_of_birth = NULL, height_cm = NULL, fitness_goal = NULL,
                    step_goal = 8000, sleep_goal_minutes = 450, water_goal = 8, current_streak = 0, longest_streak = 0,
                    emergency_contact = NULL, health_data_consent = false, consent_at = NULL, ai_buddy_enabled = false,
                    ai_consent_at = NULL, buddy_name = 'Pulsy', buddy_language = 'ENGLISH', updated_at = ?
                WHERE user_id = ?""", java.sql.Timestamp.from(now), id);

        member.setFullName(DELETED_NAME);
        member.setEmail("deleted-member-" + id + "@deleted.invalid");
        member.setPhone(null);
        member.setPasswordHash(NO_PASSWORD);
        member.setStatus("INACTIVE");
        member.setMustChangePassword(false);
        member.setRejectionReason(null);
        member.setLastLoginAt(null);
        member.setAnonymizedAt(now);
        userRepository.save(member);
    }

    private static DeletionRequestDto toDto(AccountDeletionRequest r, User member, Function<Long, String> branchName) {
        return new DeletionRequestDto(r.getId(), member.getId(), member.getUserCode(), member.getFullName(),
                member.getBranchId(), branchName.apply(member.getBranchId()), r.getStatus(), r.getReason(),
                r.getRequestedAt(), r.getProcessedAt(), r.getRejectionReason());
    }

    private static String codeOf(User member) {
        return member.getUserCode() != null ? member.getUserCode() : "#" + member.getId();
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
