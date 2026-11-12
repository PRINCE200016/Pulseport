package com.pulseport.fitplan;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.fitplan.PlanDtos.AssignRequest;
import com.pulseport.fitplan.PlanDtos.CompletionDto;
import com.pulseport.fitplan.PlanDtos.WorkoutDoneDto;
import com.pulseport.fitplan.PlanDtos.MemberPlanDto;
import com.pulseport.fitplan.PlanDtos.TemplateDto;
import com.pulseport.fitplan.PlanDtos.TemplateRequest;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.ScopedMembers;
import com.pulseport.membership.MembershipService;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * Workout and diet plans (M7.7, feature WORKOUT_PLANS). Templates are gym-wide and managed by both
 * staff roles; assigning copies the template to the member and replaces their active plan of that
 * kind. Members read their own active plans with today's workout day.
 */
@Service
@RequiredArgsConstructor
public class FitPlanService {

    private final PlanTemplateRepository templateRepository;
    private final MemberPlanRepository memberPlanRepository;
    private final ScopedMembers scopedMembers;
    private final CurrentMember currentMember;
    private final UserRepository userRepository;
    private final MembershipService membershipService;
    private final PlanFeatureGuard planFeatureGuard;
    private final TenantGuard tenantGuard;
    private final WorkoutCompletionRepository completionRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<TemplateDto> templates(PlanTemplate.Kind kind) {
        requireFeature(TenantContext.getGymId());
        List<PlanTemplate> rows = kind == null ? templateRepository.findAllByOrderByKindAscActiveDescNameAsc()
                : templateRepository.findByKindOrderByActiveDescNameAsc(kind);
        return rows.stream().map(FitPlanService::toDto).toList();
    }

    @Transactional
    @Audited(action = "PLAN_TEMPLATE_CREATED", targetType = "PLAN_TEMPLATE", targetId = "#result.id()", details = "{name: #result.name()}")
    public TemplateDto create(TemplateRequest request) {
        requireFeature(TenantContext.getGymId());
        PlanTemplate t = PlanTemplate.builder().gymId(TenantContext.getGymId()).kind(request.kind()).createdBy(TenantContext.getUserId())
                .createdAt(Instant.now(clock)).build();
        return toDto(templateRepository.save(apply(t, request)));
    }

    @Transactional
    @Audited(action = "PLAN_TEMPLATE_UPDATED", targetType = "PLAN_TEMPLATE", targetId = "#id", details = "{name: #result.name()}")
    public TemplateDto update(Long id, TemplateRequest request) {
        requireFeature(TenantContext.getGymId());
        PlanTemplate t = tenantGuard.check(templateRepository.findById(id).orElse(null), PlanTemplate::getGymId);
        if (t.getKind() != request.kind()) throw invalid("kind", "A plan cannot change between workout and diet");
        return toDto(apply(t, request));
    }

    @Transactional
    @Audited(action = "PLAN_ASSIGNED", targetType = "MEMBER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{kind: #result.kind().name(), name: #result.name()}")
    public MemberPlanDto assign(Long memberId, AssignRequest request) {
        User member = scopedMembers.require(memberId);
        requireFeature(member.getGymId());
        PlanTemplate t = tenantGuard.check(templateRepository.findById(request.templateId()).orElse(null), PlanTemplate::getGymId);
        if (!Boolean.TRUE.equals(t.getActive())) throw invalid("templateId", "This plan is not in use");
        LocalDate today = membershipService.today();
        memberPlanRepository.findByMemberIdAndKindAndActiveTrue(memberId, t.getKind()).ifPresent(old -> {
            old.setActive(false);
            memberPlanRepository.saveAndFlush(old);
        });
        MemberPlan saved = memberPlanRepository.save(MemberPlan.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(memberId).templateId(t.getId()).kind(t.getKind()).name(t.getName()).description(t.getDescription())
                .workout(t.getWorkout()).diet(t.getDiet()).startDate(request.startDate() == null ? today : request.startDate())
                .assignedBy(TenantContext.getUserId()).createdAt(Instant.now(clock)).build());
        boolean workout = t.getKind() == PlanTemplate.Kind.WORKOUT;
        notificationService.notify(member, NotificationType.PLAN_ASSIGNED, workout ? "New workout plan" : "New diet plan",
                "Your " + (workout ? "workout" : "diet") + " plan \"" + t.getName() + "\" is ready. Open it to see what to do.",
                "PLAN:" + saved.getId(), false);
        return toDto(saved, today);
    }

    @Transactional(readOnly = true)
    public List<MemberPlanDto> memberPlans(Long memberId) {
        User member = scopedMembers.require(memberId);
        requireFeature(member.getGymId());
        LocalDate today = membershipService.today();
        return memberPlanRepository.findByMemberIdAndActiveTrueOrderByKindAsc(memberId).stream().map(p -> toDto(p, today)).toList();
    }

    /** Ends the member's active plan of the kind (no plan is fine). */
    @Transactional
    @Audited(action = "PLAN_ENDED", targetType = "MEMBER", targetId = "#memberId")
    public void end(Long memberId, PlanTemplate.Kind kind) {
        User member = scopedMembers.require(memberId);
        requireFeature(member.getGymId());
        memberPlanRepository.findByMemberIdAndKindAndActiveTrue(memberId, kind).ifPresent(p -> p.setActive(false));
    }

    /** The member's own active plans; empty when the gym has no plans feature. */
    @Transactional(readOnly = true)
    public List<MemberPlanDto> mine() {
        User member = currentMember.user();
        if (!planFeatureGuard.has(member.getGymId(), PlanFeature.WORKOUT_PLANS)) return List.of();
        LocalDate today = membershipService.today();
        return memberPlanRepository.findByMemberIdAndActiveTrueOrderByKindAsc(member.getId()).stream().map(p -> toDto(p, today)).toList();
    }

    /** Ticks today's workout of the member's plan as done (D78); again the same day changes nothing. */
    @Transactional
    public WorkoutDoneDto markDone() {
        User member = currentMember.user();
        requireFeature(member.getGymId());
        LocalDate today = currentMember.today(member);
        MemberPlan plan = memberPlanRepository.findByMemberIdAndKindAndActiveTrue(member.getId(), PlanTemplate.Kind.WORKOUT)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "You have no workout plan"));
        Integer day = toDto(plan, today).todayDay();
        if (day == null) throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Your plan starts on " + plan.getStartDate());
        WorkoutCompletion done = completionRepository.findByMemberIdAndDoneDate(member.getId(), today)
                .orElseGet(() -> completionRepository.save(WorkoutCompletion.builder().gymId(member.getGymId())
                        .branchId(member.getBranchId()).memberId(member.getId()).memberPlanId(plan.getId()).doneDate(today)
                        .dayIndex(day.shortValue()).createdAt(Instant.now(clock)).build()));
        return new WorkoutDoneDto(done.getDoneDate(), done.getDayIndex());
    }

    /**
     * Ticks the plan workout of a day as done from a logged session (D91), for a day the caller has
     * already checked is editable. Quietly does nothing without WORKOUT_PLANS, a workout plan or before
     * the plan starts. @return true when the day is ticked (now or before)
     */
    @Transactional
    public boolean tickDone(User member, LocalDate date) {
        if (!planFeatureGuard.has(member.getGymId(), PlanFeature.WORKOUT_PLANS)) return false;
        MemberPlan plan = memberPlanRepository.findByMemberIdAndKindAndActiveTrue(member.getId(), PlanTemplate.Kind.WORKOUT).orElse(null);
        Integer day = plan == null ? null : dayOn(plan, date);
        if (day == null) return false;
        if (completionRepository.findByMemberIdAndDoneDate(member.getId(), date).isEmpty()) {
            completionRepository.save(WorkoutCompletion.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                    .memberId(member.getId()).memberPlanId(plan.getId()).doneDate(date).dayIndex(day.shortValue())
                    .createdAt(Instant.now(clock)).build());
        }
        return true;
    }

    /** The member's plan workout day for a date (D91), or empty without WORKOUT_PLANS, a plan or before it starts. */
    @Transactional(readOnly = true)
    public Optional<PlanContent.Day> planDay(User member, LocalDate date) {
        if (!planFeatureGuard.has(member.getGymId(), PlanFeature.WORKOUT_PLANS)) return Optional.empty();
        return memberPlanRepository.findByMemberIdAndKindAndActiveTrue(member.getId(), PlanTemplate.Kind.WORKOUT)
                .flatMap(p -> Optional.ofNullable(dayOn(p, date)).map(i -> p.getWorkout().days().get(i)));
    }

    private static Integer dayOn(MemberPlan p, LocalDate date) {
        if (p.getWorkout() == null || p.getWorkout().days().isEmpty() || date.isBefore(p.getStartDate())) return null;
        return (int) (ChronoUnit.DAYS.between(p.getStartDate(), date) % p.getWorkout().days().size());
    }

    /** Undoes today's tick (D78); only today, and nothing to undo is fine. */
    @Transactional
    public void undoDone() {
        User member = currentMember.user();
        requireFeature(member.getGymId());
        completionRepository.findByMemberIdAndDoneDate(member.getId(), currentMember.today(member)).ifPresent(completionRepository::delete);
    }

    /** Staff view of a member's workout plan completion (D78). */
    @Transactional(readOnly = true)
    public CompletionDto completion(Long memberId) {
        User member = scopedMembers.require(memberId);
        requireFeature(member.getGymId());
        return completionOf(memberId, membershipService.today());
    }

    /**
     * The member's own workout plan completion (D89), the same numbers staff see. Without WORKOUT_PLANS
     * on the gym's plan it is empty (hasPlan false, zeros), like GET /me/plans.
     */
    @Transactional(readOnly = true)
    public CompletionDto myCompletion() {
        User member = currentMember.user();
        return myCompletion(member, currentMember.today(member));
    }

    /** {@link #myCompletion()} for a member already loaded, with today in the gym timezone. */
    @Transactional(readOnly = true)
    public CompletionDto myCompletion(User member, LocalDate today) {
        if (!planFeatureGuard.has(member.getGymId(), PlanFeature.WORKOUT_PLANS)) {
            return new CompletionDto(false, 0, 0, 0, 0, List.of());
        }
        return completionOf(member.getId(), today);
    }

    private CompletionDto completionOf(Long memberId, LocalDate today) {
        MemberPlan plan = memberPlanRepository.findByMemberIdAndKindAndActiveTrue(memberId, PlanTemplate.Kind.WORKOUT).orElse(null);
        List<LocalDate> done = completionRepository.findByMemberIdAndDoneDateBetweenOrderByDoneDateDesc(memberId, today.minusDays(29), today)
                .stream().map(WorkoutCompletion::getDoneDate).toList();
        long done7 = done.stream().filter(d -> !d.isBefore(today.minusDays(6))).count();
        return new CompletionDto(plan != null, (int) done7, planned(plan, today, 7), done.size(), planned(plan, today, 30), done);
    }

    /** Plan days in the last {@code days} days, today included, from the plan start. */
    private static int planned(MemberPlan plan, LocalDate today, int days) {
        if (plan == null || plan.getStartDate().isAfter(today)) return 0;
        LocalDate from = today.minusDays(days - 1L);
        if (plan.getStartDate().isAfter(from)) from = plan.getStartDate();
        return (int) ChronoUnit.DAYS.between(from, today) + 1;
    }

    private PlanTemplate apply(PlanTemplate t, TemplateRequest r) {
        if (r.kind() == PlanTemplate.Kind.WORKOUT && r.workout() == null) throw invalid("workout", "Add the workout days");
        if (r.kind() == PlanTemplate.Kind.DIET && r.diet() == null) throw invalid("diet", "Add the meals");
        t.setName(r.name().trim());
        t.setDescription(r.description() == null || r.description().isBlank() ? null : r.description().trim());
        t.setWorkout(r.kind() == PlanTemplate.Kind.WORKOUT ? r.workout() : null);
        t.setDiet(r.kind() == PlanTemplate.Kind.DIET ? r.diet() : null);
        if (r.active() != null) t.setActive(r.active());
        t.setUpdatedAt(Instant.now(clock));
        return t;
    }

    private static TemplateDto toDto(PlanTemplate t) {
        return new TemplateDto(t.getId(), t.getKind(), t.getName(), t.getDescription(), t.getWorkout(), t.getDiet(), Boolean.TRUE.equals(t.getActive()));
    }

    private MemberPlanDto toDto(MemberPlan p, LocalDate today) {
        Integer todayDay = null;
        if (p.getWorkout() != null && !p.getWorkout().days().isEmpty() && !today.isBefore(p.getStartDate())) {
            todayDay = (int) (ChronoUnit.DAYS.between(p.getStartDate(), today) % p.getWorkout().days().size());
        }
        String by = p.getAssignedBy() == null ? null : userRepository.findById(p.getAssignedBy()).map(User::getFullName).orElse(null);
        Boolean doneToday = p.getKind() == PlanTemplate.Kind.WORKOUT
                ? completionRepository.findByMemberIdAndDoneDate(p.getMemberId(), today).isPresent() : null;
        return new MemberPlanDto(p.getId(), p.getGymId(), p.getMemberId(), p.getKind(), p.getName(), p.getDescription(), p.getWorkout(),
                p.getDiet(), p.getStartDate(), todayDay, by, doneToday);
    }

    private void requireFeature(Long gymId) {
        planFeatureGuard.require(gymId, PlanFeature.WORKOUT_PLANS);
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
