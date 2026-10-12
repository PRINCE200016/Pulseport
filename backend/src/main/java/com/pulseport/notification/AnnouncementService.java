package com.pulseport.notification;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.BranchService;
import com.pulseport.member.CurrentMember;
import com.pulseport.notification.dto.AnnouncementDto;
import com.pulseport.notification.dto.CreateAnnouncementRequest;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Announcements (spec 7.7, 9.7, 9.8). The Gym Owner posts to one branch or the whole gym; a Branch
 * Admin to their own branch only, and sees the gym-wide ones read-only. Posting notifies the
 * addressed active members in-app (Appendix C). Every announcement expires (default 30 days, at
 * most 90) so the table stays small; the daily job purges old ones.
 */
@Service
@RequiredArgsConstructor
public class AnnouncementService {

    static final Duration DEFAULT_LIFETIME = Duration.ofDays(30);
    static final Duration MAX_LIFETIME = Duration.ofDays(90);

    private final AnnouncementRepository announcementRepository;
    private final BranchService branchService;
    private final CurrentMember currentMember;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    @Transactional
    @Audited(action = "ANNOUNCEMENT_CREATED", targetType = "ANNOUNCEMENT", targetId = "#result.id()",
            gymId = "#result.gymId()",
            details = "{branchId: #result.branchId(), title: #result.title()}")
    public AnnouncementDto create(CreateAnnouncementRequest request) {
        Instant now = Instant.now(clock);
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : request.branchId();
        if (request.branchId() != null && !request.branchId().equals(branchId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Branch not found");
        }
        if (branchId != null) {
            branchService.scopedBranch(branchId);
        }
        Instant expiresAt = request.expiresAt() != null ? request.expiresAt() : now.plus(DEFAULT_LIFETIME);
        if (expiresAt.isAfter(now.plus(MAX_LIFETIME))) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "An announcement can run for at most 90 days",
                    List.of(new ApiResponse.FieldErrorItem("expiresAt", "At most 90 days from now")));
        }
        Announcement saved = announcementRepository.save(Announcement.builder().gymId(TenantContext.getGymId()).branchId(branchId)
                .title(request.title().trim()).message(request.message().trim()).createdBy(TenantContext.getUserId())
                .createdAt(now).expiresAt(expiresAt).build());
        announcementRepository.notifyMembers(saved.getGymId(), branchId, saved.getTitle(), saved.getMessage(),
                "ANNOUNCEMENT:" + saved.getId(), now);
        return AnnouncementDto.from(saved, now);
    }

    /** Newest first, expired ones included (flag active). branchId narrows the owner's list; a Branch Admin is always scoped. */
    @Transactional(readOnly = true)
    public PageResponse<AnnouncementDto> listForStaff(Long branchId, Pageable pageable) {
        Instant now = Instant.now(clock);
        Page<Announcement> page = announcementRepository.findForStaff(
                TenantContext.getRole() == Role.BRANCH_ADMIN ? null : branchId, newestFirst(pageable));
        return PageResponse.from(page, page.getContent().stream().map(a -> AnnouncementDto.from(a, now)).toList());
    }

    /** Gym-wide announcements cannot be deleted by a Branch Admin (they can see them, so FORBIDDEN rather than 404). */
    @Transactional
    @Audited(action = "ANNOUNCEMENT_DELETED", targetType = "ANNOUNCEMENT", targetId = "#id", gymId = "#result.gymId",
            details = "{branchId: #result.branchId, title: #result.title}")
    public Announcement delete(Long id) {
        Announcement announcement = announcementRepository.findById(id).orElse(null);
        tenantGuard.check(announcement, Announcement::getGymId);
        if (TenantContext.getRole() == Role.BRANCH_ADMIN) {
            if (announcement.getBranchId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Only the gym owner can delete a gym-wide announcement");
            }
            tenantGuard.checkBranchScope(announcement.getGymId(), announcement.getBranchId());
        }
        announcementRepository.delete(announcement);
        return announcement;
    }

    /** Active announcements for the member's gym and current branch, newest first. */
    @Transactional(readOnly = true)
    public PageResponse<AnnouncementDto> mine(Pageable pageable) {
        User member = currentMember.user();
        Instant now = Instant.now(clock);
        Page<Announcement> page = announcementRepository.findActiveForBranch(member.getBranchId(), now, newestFirst(pageable));
        return PageResponse.from(page, page.getContent().stream().map(a -> AnnouncementDto.from(a, now)).toList());
    }

    private static Pageable newestFirst(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
    }
}
