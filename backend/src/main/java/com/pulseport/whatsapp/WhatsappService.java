package com.pulseport.whatsapp;

import com.pulseport.attendance.AttendanceService;
import com.pulseport.attendance.dto.PunchDtos;
import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.enquiry.Enquiry;
import com.pulseport.enquiry.EnquiryRepository;
import com.pulseport.enquiry.EnquiryService;
import com.pulseport.enquiry.dto.EnquiryDtos.EnquiryDto;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.member.InactiveMemberService;
import com.pulseport.member.dto.InactiveMemberDto;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MembershipService;
import com.pulseport.membership.dto.RenewalDueDto;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import com.pulseport.whatsapp.dto.WhatsappDtos.ReminderRow;
import com.pulseport.whatsapp.dto.WhatsappDtos.SendDto;
import com.pulseport.whatsapp.dto.WhatsappDtos.SendRequest;
import com.pulseport.whatsapp.dto.WhatsappDtos.SummaryDto;
import com.pulseport.whatsapp.dto.WhatsappDtos.TemplateDto;
import com.pulseport.whatsapp.dto.WhatsappDtos.TemplateRequest;
import com.pulseport.whatsapp.dto.WhatsappDtos.TemplatesDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * WhatsApp one-tap reminders (M7.11, D50, D57, feature WHATSAPP_TOOLS). Five lists for staff, each
 * row with the message already written from the gym's template in the member's language; the
 * staff phone opens wa.me with it. Opening WhatsApp is recorded once per occasion (refKey), so a
 * row shows who already messaged. Gym Owner: any branch; Branch Admin: own branch only.
 */
@Service
@RequiredArgsConstructor
public class WhatsappService {

    static final int DEFAULT_RENEWAL_DAYS = 7;
    static final int DEFAULT_EXPIRED_DAYS = 30;
    static final int DEFAULT_INACTIVE_DAYS = 7;

    private final WhatsappTemplateRepository templateRepository;
    private final WhatsappSendRepository sendRepository;
    private final WhatsappListRepository listRepository;
    private final MembershipService membershipService;
    private final InactiveMemberService inactiveMemberService;
    private final EnquiryService enquiryService;
    private final EnquiryRepository enquiryRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final TenantGuard tenantGuard;
    private final AttendanceService attendanceService;
    private final Clock clock;

    // ---- Lists ------------------------------------------------------------------------------

    /** One list, a page at a time. days: renewal window, expired look-back or inactivity (1 to 90). */
    @Transactional(readOnly = true)
    public PageResponse<ReminderRow> list(WhatsappKind kind, Long branchId, Integer days, TemplateLanguage language, Pageable pageable) {
        requireFeature();
        Long scope = scopeBranch(branchId);
        Pageable page = PageRequest.of(pageable.getPageNumber(), Math.min(Math.max(pageable.getPageSize(), 1), 100));
        LocalDate today = membershipService.today();
        Context ctx = context();
        PageResponse<Draft> drafts = switch (kind) {
            case RENEWAL_DUE -> renewals(days(days, DEFAULT_RENEWAL_DAYS), scope, page);
            case EXPIRED -> lapsed(days(days, DEFAULT_EXPIRED_DAYS), scope, page, today);
            case BIRTHDAY -> birthdays(scope, page, today);
            case INACTIVE -> inactive(days(days, DEFAULT_INACTIVE_DAYS), scope, page);
            case FOLLOW_UP -> followUps(scope, page);
            case NOT_COMING -> notComing(days, scope, page, today);
        };
        return withMessages(kind, drafts, language, ctx);
    }

    /** Rows per list for the tabs (default windows). */
    @Transactional(readOnly = true)
    public SummaryDto summary(Long branchId) {
        requireFeature();
        Long scope = scopeBranch(branchId);
        LocalDate today = membershipService.today();
        Pageable one = PageRequest.of(0, 1);
        Map<WhatsappKind, Long> counts = new EnumMap<>(WhatsappKind.class);
        counts.put(WhatsappKind.RENEWAL_DUE, membershipService.renewalsDue(DEFAULT_RENEWAL_DAYS, scope, one).getTotalItems());
        counts.put(WhatsappKind.EXPIRED, listRepository.findLapsed(today.minusDays(DEFAULT_EXPIRED_DAYS), today.minusDays(1), today,
                scope, one).getTotalElements());
        counts.put(WhatsappKind.BIRTHDAY, birthdayPage(scope, one, today).getTotalElements());
        counts.put(WhatsappKind.INACTIVE, inactiveMemberService.list(DEFAULT_INACTIVE_DAYS, scope, one).getTotalItems());
        boolean enquiries = planFeatureGuard.has(TenantContext.getGymId(), PlanFeature.ENQUIRIES);
        counts.put(WhatsappKind.FOLLOW_UP, enquiries ? enquiryService.list(EnquiryService.View.DUE, scope, null, one).getTotalItems() : 0L);
        counts.put(WhatsappKind.NOT_COMING, (long) attendanceService.notComing(null, scope).size());
        return new SummaryDto(counts, enquiries);
    }

    /** One row before its message: who, the facts the template may use, and the occasion. */
    private record Draft(Long targetId, String name, String phone, Long branchId, String branchName, String planName,
                         LocalDate date, Long days, String refKey, String uiLanguage) {}

    private PageResponse<Draft> renewals(int days, Long scope, Pageable page) {
        PageResponse<RenewalDueDto> due = membershipService.renewalsDue(days, scope, page);
        Map<Long, User> users = users(due.getItems().stream().map(RenewalDueDto::memberId).toList());
        return map(due, r -> new Draft(r.memberId(), r.fullName(), r.phone(), r.branchId(), r.branchName(), r.planName(),
                r.endDate(), r.daysLeft(), "m" + r.membershipId() + "-" + r.endDate(), uiLanguage(users.get(r.memberId()))));
    }

    private PageResponse<Draft> lapsed(int days, Long scope, Pageable page, LocalDate today) {
        Page<MemberMembership> rows = listRepository.findLapsed(today.minusDays(days), today.minusDays(1), today, scope,
                PageRequest.of(page.getPageNumber(), page.getPageSize(), Sort.by(Sort.Order.desc("endDate"), Sort.Order.asc("id"))));
        Map<Long, User> users = users(rows.getContent().stream().map(MemberMembership::getMemberId).toList());
        Map<Long, String> plans = membershipService.planNames(rows.getContent().stream().map(MemberMembership::getPlanId).toList());
        Map<Long, String> branches = branchNames(users.values().stream().map(User::getBranchId).toList());
        return PageResponse.from(rows, rows.getContent().stream().map(m -> {
            User u = users.get(m.getMemberId());
            Long branch = u == null ? m.getBranchId() : u.getBranchId();
            return new Draft(m.getMemberId(), u == null ? null : u.getFullName(), u == null ? null : u.getPhone(), branch,
                    branches.get(branch), plans.get(m.getPlanId()), m.getEndDate(), ChronoUnit.DAYS.between(m.getEndDate(), today),
                    "m" + m.getId(), uiLanguage(u));
        }).toList());
    }

    private PageResponse<Draft> birthdays(Long scope, Pageable page, LocalDate today) {
        Page<User> rows = birthdayPage(scope, PageRequest.of(page.getPageNumber(), page.getPageSize(),
                Sort.by(Sort.Order.asc("fullName"), Sort.Order.asc("id"))), today);
        Map<Long, String> branches = branchNames(rows.getContent().stream().map(User::getBranchId).toList());
        return PageResponse.from(rows, rows.getContent().stream().map(u -> new Draft(u.getId(), u.getFullName(), u.getPhone(),
                u.getBranchId(), branches.get(u.getBranchId()), null, today, null, "y" + today.getYear(), u.getUiLanguage())).toList());
    }

    private Page<User> birthdayPage(Long scope, Pageable page, LocalDate today) {
        boolean leapDay = today.getMonthValue() == 2 && today.getDayOfMonth() == 28 && !today.isLeapYear();
        return listRepository.findBirthdays(today.getMonthValue(), today.getDayOfMonth(), leapDay, scope, page);
    }

    private PageResponse<Draft> inactive(int days, Long scope, Pageable page) {
        PageResponse<InactiveMemberDto> rows = inactiveMemberService.list(days, scope, page);
        Map<Long, User> users = users(rows.getItems().stream().map(InactiveMemberDto::id).toList());
        return map(rows, r -> new Draft(r.id(), r.fullName(), r.phone(), r.branchId(), r.branchName(), null, r.lastActiveDate(),
                r.daysInactive(), "a" + r.lastActiveDate(), uiLanguage(users.get(r.id()))));
    }

    /** The attendance not-coming list (D77), at most 200 rows, paged here. One nudge per member per day (refKey). */
    private PageResponse<Draft> notComing(Integer days, Long scope, Pageable page, LocalDate today) {
        List<PunchDtos.NotComingMember> all = attendanceService.notComing(days, scope);
        int from = Math.min(page.getPageNumber() * page.getPageSize(), all.size());
        List<PunchDtos.NotComingMember> slice = all.subList(from, Math.min(from + page.getPageSize(), all.size()));
        List<Draft> rows = slice.stream().map(r -> new Draft(r.memberId(), r.fullName(), r.phone(), r.branchId(), r.branchName(), null,
                r.lastVisit(), r.daysSince(), "d" + today, r.uiLanguage())).toList();
        int pages = (int) Math.ceil(all.size() / (double) page.getPageSize());
        return new PageResponse<>(rows, page.getPageNumber(), page.getPageSize(), all.size(), pages);
    }

    private PageResponse<Draft> followUps(Long scope, Pageable page) {
        // EnquiryService checks the ENQUIRIES feature (403 FEATURE_NOT_IN_PLAN without it)
        PageResponse<EnquiryDto> rows = enquiryService.list(EnquiryService.View.DUE, scope, null, page);
        return map(rows, e -> new Draft(e.id(), e.name(), e.phone(), e.branchId(), e.branchName(), e.interest(), e.nextFollowUp(),
                null, "f" + e.nextFollowUp(), null));
    }

    private PageResponse<ReminderRow> withMessages(WhatsappKind kind, PageResponse<Draft> drafts, TemplateLanguage override, Context ctx) {
        Map<String, WhatsappSend> sent = sendRepository.findByGymIdAndKindAndTargetIdIn(ctx.gym().getId(), kind,
                        drafts.getItems().stream().map(Draft::targetId).distinct().toList()).stream()
                .collect(Collectors.toMap(s -> s.getTargetId() + "|" + s.getRefKey(), Function.identity(), (a, b) -> a));
        Map<Long, String> senders = userNames(sent.values().stream().map(WhatsappSend::getSentBy).toList());
        List<ReminderRow> rows = drafts.getItems().stream().map(d -> {
            TemplateLanguage language = override != null ? override : TemplateLanguage.ofUiLanguage(d.uiLanguage());
            String message = WhatsappTemplates.render(ctx.body(kind, language), language,
                    new WhatsappTemplates.Values(d.name(), d.planName(), d.date(), d.days(), ctx.gym().getName(), d.branchName()));
            WhatsappSend s = sent.get(d.targetId() + "|" + d.refKey());
            return new ReminderRow(kind, d.targetId(), d.name(), d.phone(), d.branchId(), d.branchName(), d.planName(), d.date(),
                    d.days(), d.refKey(), language, message, s == null ? null : s.getSentAt(),
                    s == null ? null : senders.get(s.getSentBy()));
        }).toList();
        return new PageResponse<>(rows, drafts.getPage(), drafts.getSize(), drafts.getTotalItems(), drafts.getTotalPages());
    }

    // ---- Sends ------------------------------------------------------------------------------

    /**
     * Records that the caller opened WhatsApp for this occasion. The target must be in the caller's
     * scope (404 otherwise). Repeating it changes nothing and returns the first record. gymId is the
     * caller's gym (TenantContext), passed in for the audit row.
     */
    @Transactional
    @Audited(action = "WHATSAPP_REMINDER_SENT", targetType = "WHATSAPP_SEND", targetId = "#request.targetId()", gymId = "#gymId",
            details = "{kind: #request.kind().name(), refKey: #request.refKey()}")
    public SendDto send(Long gymId, SendRequest request) {
        requireFeature();
        Long branchId = targetBranch(request.kind(), request.targetId());
        WhatsappSend saved = sendRepository.findByGymIdAndKindAndTargetIdAndRefKey(gymId, request.kind(), request.targetId(),
                        request.refKey())
                .orElseGet(() -> sendRepository.save(WhatsappSend.builder().gymId(gymId).branchId(branchId).kind(request.kind())
                        .targetId(request.targetId()).refKey(request.refKey()).sentBy(TenantContext.getUserId())
                        .sentAt(Instant.now(clock)).build()));
        return new SendDto(saved.getKind(), saved.getTargetId(), saved.getRefKey(), saved.getSentAt(),
                userNames(List.of(saved.getSentBy())).get(saved.getSentBy()));
    }

    /** The branch of the member or enquiry, after checking it is in the caller's scope. */
    private Long targetBranch(WhatsappKind kind, Long targetId) {
        if (kind == WhatsappKind.FOLLOW_UP) {
            planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.ENQUIRIES);
            Enquiry e = enquiryRepository.findById(targetId).orElseThrow(WhatsappService::notFound);
            tenantGuard.checkBranchScope(e.getGymId(), e.getBranchId());
            return e.getBranchId();
        }
        User u = userRepository.findById(targetId).filter(x -> x.getRole() == Role.MEMBER).orElseThrow(WhatsappService::notFound);
        tenantGuard.checkBranchScope(u.getGymId(), u.getBranchId());
        return u.getBranchId();
    }

    // ---- Templates --------------------------------------------------------------------------

    /** Every list in both languages: the gym's wording where set, else the built-in one. */
    @Transactional(readOnly = true)
    public TemplatesDto templates() {
        requireFeature();
        Map<String, WhatsappTemplate> own = ownTemplates(TenantContext.getGymId());
        List<TemplateDto> all = new ArrayList<>();
        for (WhatsappKind kind : WhatsappKind.values()) {
            for (TemplateLanguage language : TemplateLanguage.values()) {
                all.add(toDto(kind, language, own.get(kind + "|" + language)));
            }
        }
        return new TemplatesDto(all, WhatsappTemplates.PLACEHOLDERS);
    }

    /** Gym Owner: sets the wording of one list and language; a blank body goes back to the built-in one. */
    @Transactional
    @Audited(action = "WHATSAPP_TEMPLATE_UPDATED", targetType = "WHATSAPP_TEMPLATE", gymId = "#gymId",
            details = "{kind: #kind.name(), language: #language.name(), custom: #result.custom()}")
    public TemplateDto updateTemplate(Long gymId, WhatsappKind kind, TemplateLanguage language, TemplateRequest request) {
        requireFeature();
        String body = request.body() == null ? "" : request.body().trim();
        Optional<WhatsappTemplate> existing = templateRepository.findByGymIdAndKindAndLanguage(gymId, kind, language);
        if (body.isEmpty() || body.equals(WhatsappTemplates.defaultBody(kind, language))) {
            existing.ifPresent(templateRepository::delete);
            return toDto(kind, language, null);
        }
        var unknown = WhatsappTemplates.unknownPlaceholders(body);
        if (!unknown.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Unknown placeholder",
                    List.of(new ApiResponse.FieldErrorItem("body", "Unknown placeholder " + String.join(", ", unknown)
                            + ". Use " + WhatsappTemplates.PLACEHOLDERS.stream().map(p -> "{" + p + "}").collect(Collectors.joining(" ")))));
        }
        WhatsappTemplate t = existing.orElseGet(() -> WhatsappTemplate.builder().gymId(gymId).kind(kind).language(language).build());
        t.setBody(body);
        t.setUpdatedBy(TenantContext.getUserId());
        t.setUpdatedAt(Instant.now(clock));
        return toDto(kind, language, templateRepository.save(t));
    }

    private static TemplateDto toDto(WhatsappKind kind, TemplateLanguage language, WhatsappTemplate own) {
        String fallback = WhatsappTemplates.defaultBody(kind, language);
        return new TemplateDto(kind, language, own == null ? fallback : own.getBody(), fallback, own != null,
                own == null ? null : own.getUpdatedAt());
    }

    private Map<String, WhatsappTemplate> ownTemplates(Long gymId) {
        return templateRepository.findByGymId(gymId).stream()
                .collect(Collectors.toMap(t -> t.getKind() + "|" + t.getLanguage(), Function.identity(), (a, b) -> a));
    }

    // ---- Internals --------------------------------------------------------------------------

    /** The caller's gym and its templates, read once per request. */
    private record Context(Gym gym, Map<String, WhatsappTemplate> own) {
        String body(WhatsappKind kind, TemplateLanguage language) {
            WhatsappTemplate t = own.get(kind + "|" + language);
            return t == null ? WhatsappTemplates.defaultBody(kind, language) : t.getBody();
        }
    }

    private Context context() {
        Long gymId = TenantContext.getGymId();
        Gym gym = gymRepository.findById(gymId).orElseThrow(WhatsappService::notFound);
        return new Context(gym, ownTemplates(gymId));
    }

    private static int days(Integer days, int fallback) {
        int value = days == null ? fallback : days;
        if (value < 1 || value > 90) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "days must be between 1 and 90",
                    List.of(new ApiResponse.FieldErrorItem("days", "days must be between 1 and 90")));
        }
        return value;
    }

    private Long scopeBranch(Long branchId) {
        if (TenantContext.getRole() == Role.BRANCH_ADMIN) return TenantContext.getBranchId();
        if (branchId != null) branchService.scopedBranch(branchId);
        return branchId;
    }

    private void requireFeature() {
        planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.WHATSAPP_TOOLS);
    }

    private Map<Long, User> users(Collection<Long> ids) {
        return userRepository.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private Map<Long, String> userNames(Collection<Long> ids) {
        return users(ids).values().stream().collect(Collectors.toMap(User::getId, User::getFullName));
    }

    private Map<Long, String> branchNames(Collection<Long> ids) {
        return branchRepository.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getName, (a, b) -> a));
    }

    private static String uiLanguage(User u) {
        return u == null ? null : u.getUiLanguage();
    }

    private static <T> PageResponse<Draft> map(PageResponse<T> page, Function<T, Draft> f) {
        return new PageResponse<>(page.getItems().stream().map(f).toList(), page.getPage(), page.getSize(), page.getTotalItems(), page.getTotalPages());
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "Not found");
    }
}
