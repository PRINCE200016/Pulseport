package com.pulseport.fitplan;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.fitplan.PlanDtos.AssignRequest;
import com.pulseport.fitplan.PlanDtos.MemberPlanDto;
import com.pulseport.fitplan.PlanDtos.TemplateDto;
import com.pulseport.fitplan.PlanDtos.TemplateRequest;
import com.pulseport.gym.PlanFeatureGuard;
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
        return new MemberPlanDto(p.getId(), p.getGymId(), p.getMemberId(), p.getKind(), p.getName(), p.getDescription(), p.getWorkout(),
                p.getDiet(), p.getStartDate(), todayDay, by);
    }

    private void requireFeature(Long gymId) {
        planFeatureGuard.require(gymId, PlanFeature.WORKOUT_PLANS);
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
