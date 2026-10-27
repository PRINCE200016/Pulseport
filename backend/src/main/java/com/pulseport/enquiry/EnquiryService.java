package com.pulseport.enquiry;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.enquiry.dto.EnquiryDtos.CreateRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.DetailDto;
import com.pulseport.enquiry.dto.EnquiryDtos.EnquiryDto;
import com.pulseport.enquiry.dto.EnquiryDtos.NoteDto;
import com.pulseport.enquiry.dto.EnquiryDtos.NoteRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.StatusRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.SummaryDto;
import com.pulseport.enquiry.dto.EnquiryDtos.TrialRequest;
import com.pulseport.enquiry.dto.EnquiryDtos.UpdateRequest;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.membership.MembershipService;
import com.pulseport.platform.PlanFeature;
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

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Enquiries and trial passes (M7.2, feature ENQUIRIES). The Gym Owner works across branches; a
 * Branch Admin only on their own branch (branch filter plus TenantGuard). Out of scope is 404.
 */
@Service
@RequiredArgsConstructor
public class EnquiryService {

    /** List views of the staff screen. DUE: open enquiries whose follow-up is today or earlier. */
    public enum View { DUE, OPEN, TRIAL, JOINED, LOST, ALL }

    static final Set<EnquiryStatus> OPEN = EnumSet.of(EnquiryStatus.NEW, EnquiryStatus.FOLLOW_UP, EnquiryStatus.TRIAL);
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);

    private final EnquiryRepository enquiryRepository;
    private final EnquiryNoteRepository noteRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final UserRepository userRepository;
    private final MembershipService membershipService;
    private final PlanFeatureGuard planFeatureGuard;
    private final TenantGuard tenantGuard;
    private final TrialVisitRepository trialVisitRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<EnquiryDto> list(View view, Long branchId, String q, Pageable pageable) {
        requireFeature();
        LocalDate today = membershipService.today();
        Collection<EnquiryStatus> statuses = switch (view == null ? View.OPEN : view) {
            case DUE, OPEN -> OPEN;
            case TRIAL -> Set.of(EnquiryStatus.TRIAL);
            case JOINED -> Set.of(EnquiryStatus.JOINED);
            case LOST -> Set.of(EnquiryStatus.LOST);
            case ALL -> EnumSet.allOf(EnquiryStatus.class);
        };
        String needle = q == null ? "" : q.trim().toLowerCase();
        boolean due = view == View.DUE;
        // Due and open lists: soonest follow-up first; the others: newest first
        Sort sort = due || view == null || view == View.OPEN
                ? Sort.by(Sort.Order.asc("nextFollowUp").nullsLast(), Sort.Order.desc("id"))
                : Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.DESC, "id"));
        Page<Enquiry> page = enquiryRepository.search(scopeBranch(branchId), statuses, needle, "%" + needle + "%", !due,
                EARLIEST, today, PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100), sort));
        Map<Long, String> branches = branchNames(page.getContent().stream().map(Enquiry::getBranchId).toList());
        return PageResponse.from(page, page.getContent().stream()
                .map(e -> EnquiryDto.from(e, branches.get(e.getBranchId()), today)).toList());
    }

    @Transactional(readOnly = true)
    public SummaryDto summary(Long branchId) {
        requireFeature();
        Long scope = scopeBranch(branchId);
        LocalDate today = membershipService.today();
        Map<EnquiryStatus, Long> byStatus = new EnumMap<>(EnquiryStatus.class);
        for (EnquiryStatus s : EnquiryStatus.values()) byStatus.put(s, 0L);
        for (Object[] row : enquiryRepository.countByStatus(scope)) byStatus.put((EnquiryStatus) row[0], (Long) row[1]);
        long dueToday = enquiryRepository.countFollowUps(scope, OPEN, today, today);
        long overdue = enquiryRepository.countFollowUps(scope, OPEN, EARLIEST, today.minusDays(1));
        long open = OPEN.stream().mapToLong(byStatus::get).sum();
        return new SummaryDto(byStatus, dueToday, overdue, open);
    }

    @Transactional(readOnly = true)
    public DetailDto detail(Long id) {
        requireFeature();
        Enquiry e = scoped(id);
        List<EnquiryNote> notes = noteRepository.findByEnquiryIdOrderByCreatedAtAscIdAsc(e.getId());
        Map<Long, String> names = userRepository.findAllById(notes.stream().map(EnquiryNote::getCreatedBy).filter(Objects::nonNull)
                .distinct().toList()).stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return new DetailDto(toDto(e), notes.stream().map(n -> NoteDto.from(n, names.get(n.getCreatedBy()))).toList());
    }

    @Transactional
    @Audited(action = "ENQUIRY_CREATED", targetType = "ENQUIRY", targetId = "#result.id()", gymId = "#result.gymId()",
            details = "{branchId: #result.branchId(), source: #result.source().name()}")
    public EnquiryDto create(CreateRequest request) {
        requireFeature();
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : request.branchId();
        if (branchId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Choose a branch",
                    List.of(new ApiResponse.FieldErrorItem("branchId", "Branch is required")));
        }
        if (request.branchId() != null && !request.branchId().equals(branchId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Branch not found");
        }
        branchService.scopedBranch(branchId);
        Instant now = Instant.now(clock);
        Enquiry saved = enquiryRepository.save(Enquiry.builder().gymId(TenantContext.getGymId()).branchId(branchId)
                .name(request.name().trim()).phone(request.phone().trim()).email(blankToNull(request.email()))
                .source(request.source()).interest(blankToNull(request.interest()))
                .status(request.nextFollowUp() != null ? EnquiryStatus.FOLLOW_UP : EnquiryStatus.NEW)
                .nextFollowUp(request.nextFollowUp()).createdBy(TenantContext.getUserId()).createdAt(now).updatedAt(now).build());
        if (request.note() != null && !request.note().isBlank()) {
            addNoteRow(saved, request.note(), now);
        }
        return toDto(saved);
    }

    @Transactional
    @Audited(action = "ENQUIRY_UPDATED", targetType = "ENQUIRY", targetId = "#id", gymId = "#result.gymId()")
    public EnquiryDto update(Long id, UpdateRequest request) {
        requireFeature();
        Enquiry e = scoped(id);
        e.setName(request.name().trim());
        e.setPhone(request.phone().trim());
        e.setEmail(blankToNull(request.email()));
        e.setSource(request.source());
        e.setInterest(blankToNull(request.interest()));
        e.setNextFollowUp(request.nextFollowUp());
        if (e.getStatus() == EnquiryStatus.NEW && request.nextFollowUp() != null) e.setStatus(EnquiryStatus.FOLLOW_UP);
        e.setUpdatedAt(Instant.now(clock));
        return toDto(e);
    }

    @Transactional
    public NoteDto addNote(Long id, NoteRequest request) {
        requireFeature();
        Enquiry e = scoped(id);
        Instant now = Instant.now(clock);
        if (request.nextFollowUp() != null) {
            e.setNextFollowUp(request.nextFollowUp());
            if (e.getStatus() == EnquiryStatus.NEW) e.setStatus(EnquiryStatus.FOLLOW_UP);
        }
        e.setUpdatedAt(now);
        EnquiryNote note = addNoteRow(e, request.note(), now);
        String name = userRepository.findById(TenantContext.getUserId()).map(User::getFullName).orElse(null);
        return NoteDto.from(note, name);
    }

    /**
     * Moves the enquiry along. LOST needs a reason; JOINED may link the member created from it (a
     * member of the same gym); reopening a closed enquiry goes to FOLLOW_UP. TRIAL is set by
     * {@link #startTrial}.
     */
    @Transactional
    @Audited(action = "ENQUIRY_STATUS_CHANGED", targetType = "ENQUIRY", targetId = "#id", gymId = "#result.gymId()",
            details = "{status: #result.status().name()}")
    public EnquiryDto changeStatus(Long id, StatusRequest request) {
        requireFeature();
        Enquiry e = scoped(id);
        switch (request.status()) {
            case LOST -> {
                if (request.lostReason() == null || request.lostReason().isBlank()) {
                    throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Say why the enquiry was lost",
                            List.of(new ApiResponse.FieldErrorItem("lostReason", "Reason is required")));
                }
                e.setLostReason(request.lostReason().trim());
                e.setNextFollowUp(null);
            }
            case JOINED -> {
                if (request.memberId() != null) {
                    User member = userRepository.findById(request.memberId()).orElse(null);
                    tenantGuard.check(member, User::getGymId);
                    if (member.getRole() != Role.MEMBER) throw new BusinessException(ErrorCode.NOT_FOUND, "Member not found");
                    e.setMemberId(member.getId());
                }
                e.setNextFollowUp(null);
                e.setLostReason(null);
            }
            case TRIAL -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Start a trial pass instead",
                    List.of(new ApiResponse.FieldErrorItem("status", "Use the trial pass action")));
            case NEW, FOLLOW_UP -> {
                e.setLostReason(null);
                if (request.nextFollowUp() != null) e.setNextFollowUp(request.nextFollowUp());
            }
        }
        e.setStatus(request.status() == EnquiryStatus.NEW && e.getNextFollowUp() != null ? EnquiryStatus.FOLLOW_UP : request.status());
        e.setUpdatedAt(Instant.now(clock));
        return toDto(e);
    }

    /** A free trial of 1-7 days with a short shareable code; the follow-up is set to the last trial day. */
    @Transactional
    @Audited(action = "ENQUIRY_TRIAL_STARTED", targetType = "ENQUIRY", targetId = "#id", gymId = "#result.gymId()",
            details = "{trialCode: #result.trialCode(), trialEnd: #result.trialEnd().toString()}")
    public EnquiryDto startTrial(Long id, TrialRequest request) {
        requireFeature();
        Enquiry e = scoped(id);
        if (!e.getStatus().open()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Reopen the enquiry before starting a trial");
        }
        LocalDate today = membershipService.today();
        LocalDate start = request.startDate() == null ? today : request.startDate();
        if (start.isBefore(today)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "A trial cannot start in the past",
                    List.of(new ApiResponse.FieldErrorItem("startDate", "Choose today or a later date")));
        }
        if (e.getTrialCode() == null) e.setTrialCode(newTrialCode());
        e.setTrialStart(start);
        e.setTrialEnd(start.plusDays(request.days() - 1L));
        e.setStatus(EnquiryStatus.TRIAL);
        e.setNextFollowUp(e.getTrialEnd());
        e.setUpdatedAt(Instant.now(clock));
        return toDto(e);
    }

    private EnquiryNote addNoteRow(Enquiry e, String text, Instant now) {
        return noteRepository.save(EnquiryNote.builder().gymId(e.getGymId()).enquiryId(e.getId()).note(text.trim())
                .createdBy(TenantContext.getUserId()).createdAt(now).build());
    }

    /** The days a trial pass holder checked in (D76), newest first. */
    @Transactional(readOnly = true)
    public java.util.List<com.pulseport.enquiry.dto.EnquiryDtos.TrialVisitDto> trialVisits(Long id) {
        requireFeature();
        Enquiry e = scoped(id);
        return trialVisitRepository.findOfEnquiry(e.getGymId(), e.getId()).stream()
                .map(v -> new com.pulseport.enquiry.dto.EnquiryDtos.TrialVisitDto(v.getVisitDate(), v.getCheckInAt())).toList();
    }

    private Enquiry scoped(Long id) {
        return tenantGuard.check(enquiryRepository.findById(id).orElse(null), Enquiry::getGymId, Enquiry::getBranchId);
    }

    /** A Branch Admin is always on their own branch; an owner's branchId must be one of their branches. */
    private Long scopeBranch(Long branchId) {
        if (TenantContext.getRole() == Role.BRANCH_ADMIN) return TenantContext.getBranchId();
        if (branchId != null) branchService.scopedBranch(branchId);
        return branchId;
    }

    private void requireFeature() {
        planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.ENQUIRIES);
    }

    private EnquiryDto toDto(Enquiry e) {
        return EnquiryDto.from(e, branchNames(List.of(e.getBranchId())).get(e.getBranchId()), membershipService.today());
    }

    private Map<Long, String> branchNames(Collection<Long> ids) {
        return branchRepository.findAllById(ids.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getName, (a, b) -> a));
    }

    private String newTrialCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder code = new StringBuilder("TR");
            for (int i = 0; i < 6; i++) code.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            if (!enquiryRepository.existsByTrialCode(code.toString())) return code.toString();
        }
        throw new BusinessException(ErrorCode.INTERNAL_ERROR, "Could not create a trial code");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

}
