package com.pulseport.training;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.ScopedMembers;
import com.pulseport.membership.FreezeService;
import com.pulseport.membership.MembershipService;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import com.pulseport.training.dto.TrainingDtos.MemberPackageDto;
import com.pulseport.training.dto.TrainingDtos.PackageDto;
import com.pulseport.training.dto.TrainingDtos.PackageRequest;
import com.pulseport.training.dto.TrainingDtos.SellRequest;
import com.pulseport.training.dto.TrainingDtos.SessionRequest;
import com.pulseport.training.dto.TrainingDtos.SummaryDto;
import com.pulseport.training.dto.TrainingDtos.SummaryRow;
import com.pulseport.training.dto.TrainingDtos.TrainerDto;
import com.pulseport.training.dto.TrainingDtos.TrainerRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Trainers, PT packages, packages sold to members and their sessions (M7.5, feature
 * PERSONAL_TRAINING). The Gym Owner manages packages; trainers, sales and sessions are open to both
 * staff roles within their scope (a Branch Admin: own branch). Out of scope is 404.
 */
@Service
@RequiredArgsConstructor
public class PtService {

    private final TrainerRepository trainerRepository;
    private final PtPackageRepository packageRepository;
    private final MemberPtPackageRepository memberPackageRepository;
    private final PtSessionRepository sessionRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final ScopedMembers scopedMembers;
    private final CurrentMember currentMember;
    private final MembershipService membershipService;
    private final FreezeService freezeService;
    private final PlanFeatureGuard planFeatureGuard;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    // ── trainers ───────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<TrainerDto> trainers(Long branchId) {
        requireFeature();
        List<Trainer> rows = trainerRepository.findForStaff(scopeBranch(branchId));
        Map<Long, String> branches = branchNames(rows.stream().map(Trainer::getBranchId).toList());
        return rows.stream().map(t -> toDto(t, branches.get(t.getBranchId()))).toList();
    }

    @Transactional
    @Audited(action = "TRAINER_CREATED", targetType = "TRAINER", targetId = "#result.id()", details = "{name: #result.name()}")
    public TrainerDto createTrainer(TrainerRequest request) {
        requireFeature();
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : request.branchId();
        if (branchId == null) throw invalid("branchId", "Choose a branch");
        if (request.branchId() != null && !request.branchId().equals(branchId)) throw new BusinessException(ErrorCode.NOT_FOUND, "Branch not found");
        Branch branch = branchService.scopedBranch(branchId);
        Trainer saved = trainerRepository.save(apply(Trainer.builder().gymId(branch.getGymId()).branchId(branch.getId())
                .createdAt(Instant.now(clock)).build(), request));
        return toDto(saved, branch.getName());
    }

    @Transactional
    @Audited(action = "TRAINER_UPDATED", targetType = "TRAINER", targetId = "#id", details = "{name: #result.name(), active: #result.active()}")
    public TrainerDto updateTrainer(Long id, TrainerRequest request) {
        requireFeature();
        Trainer trainer = tenantGuard.check(trainerRepository.findById(id).orElse(null), Trainer::getGymId, Trainer::getBranchId);
        apply(trainer, request);
        return toDto(trainer, branchNames(List.of(trainer.getBranchId())).get(trainer.getBranchId()));
    }

    // ── packages ───────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PackageDto> packages() {
        requireFeature();
        return packageRepository.findAllByOrderByActiveDescNameAsc().stream().map(PtService::toDto).toList();
    }

    @Transactional
    @Audited(action = "PT_PACKAGE_CREATED", targetType = "PT_PACKAGE", targetId = "#result.id()", details = "{name: #result.name()}")
    public PackageDto createPackage(PackageRequest request) {
        requireFeature();
        return toDto(packageRepository.save(apply(PtPackage.builder().gymId(TenantContext.getGymId()).createdAt(Instant.now(clock)).build(),
                request)));
    }

    @Transactional
    @Audited(action = "PT_PACKAGE_UPDATED", targetType = "PT_PACKAGE", targetId = "#id", details = "{name: #result.name()}")
    public PackageDto updatePackage(Long id, PackageRequest request) {
        requireFeature();
        PtPackage pkg = tenantGuard.check(packageRepository.findById(id).orElse(null), PtPackage::getGymId);
        return toDto(apply(pkg, request));
    }

    // ── sales and sessions ─────────────────────────────────────────────────────────

    @Transactional
    @Audited(action = "PT_PACKAGE_SOLD", targetType = "MEMBER", targetId = "#memberId", gymId = "#result.gymId()",
            details = "{packageName: #result.packageName(), sessions: #result.sessionsTotal(), amount: #result.amount()}")
    public MemberPackageDto sell(Long memberId, SellRequest request) {
        User member = scopedMembers.require(memberId);
        requireFeature();
        PtPackage pkg = tenantGuard.check(packageRepository.findById(request.packageId()).orElse(null), PtPackage::getGymId);
        if (!Boolean.TRUE.equals(pkg.getActive())) throw invalid("packageId", "This package is not on sale");
        Trainer trainer = request.trainerId() == null ? null : activeTrainer(request.trainerId());
        LocalDate today = membershipService.today();
        LocalDate start = request.startDate() == null ? today : request.startDate();
        if (start.isBefore(today.minusDays(30))) throw invalid("startDate", "The start can be at most 30 days ago");
        MemberPtPackage saved = memberPackageRepository.save(MemberPtPackage.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                .memberId(memberId).packageId(pkg.getId()).trainerId(trainer == null ? null : trainer.getId()).packageName(pkg.getName())
                .sessionsTotal(pkg.getSessions()).startDate(start).endDate(start.plusDays(pkg.getValidityDays() - 1L))
                .amount(request.amount() != null ? request.amount() : pkg.getPrice()).createdBy(TenantContext.getUserId())
                .createdAt(Instant.now(clock)).build());
        return toDtos(List.of(saved), today).get(0);
    }

    @Transactional(readOnly = true)
    public List<MemberPackageDto> memberPackages(Long memberId) {
        scopedMembers.require(memberId);
        requireFeature();
        return toDtos(memberPackageRepository.findByMemberIdOrderByStartDateDescIdDesc(memberId), membershipService.today());
    }

    /** Logs one session; the package completes when the last session is used. */
    @Transactional
    @Audited(action = "PT_SESSION_LOGGED", targetType = "MEMBER", targetId = "#result.memberId()", gymId = "#result.gymId()",
            details = "{memberPackageId: #id, sessionsUsed: #result.sessionsUsed()}")
    public MemberPackageDto logSession(Long id, SessionRequest request) {
        requireFeature();
        MemberPtPackage pkg = tenantGuard.check(memberPackageRepository.findById(id).orElse(null), MemberPtPackage::getGymId,
                MemberPtPackage::getBranchId);
        LocalDate today = membershipService.today();
        LocalDate date = request.date() == null ? today : request.date();
        if (pkg.getStatus() != MemberPtPackage.Status.ACTIVE || pkg.getSessionsUsed() >= pkg.getSessionsTotal()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "No sessions left on this package");
        }
        if (date.isAfter(today) || date.isBefore(pkg.getStartDate()) || date.isAfter(pkg.getEndDate())) {
            throw invalid("date", "The session date must be within the package dates and not in the future");
        }
        // D67: no PT sessions while the membership is frozen
        freezeService.frozenOn(pkg.getMemberId(), date).ifPresent(f -> {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "The membership is frozen on that date");
        });
        Trainer trainer = request.trainerId() == null ? null : activeTrainer(request.trainerId());
        sessionRepository.save(PtSession.builder().gymId(pkg.getGymId()).branchId(pkg.getBranchId()).memberPackageId(pkg.getId())
                .memberId(pkg.getMemberId()).trainerId(trainer != null ? trainer.getId() : pkg.getTrainerId()).sessionDate(date)
                .note(request.note() == null || request.note().isBlank() ? null : request.note().trim())
                .createdBy(TenantContext.getUserId()).createdAt(Instant.now(clock)).build());
        pkg.setSessionsUsed(pkg.getSessionsUsed() + 1);
        if (pkg.getSessionsUsed().equals(pkg.getSessionsTotal())) pkg.setStatus(MemberPtPackage.Status.COMPLETED);
        return toDtos(List.of(pkg), today).get(0);
    }

    /** Per trainer for the month: sessions taken, packages sold with them, sales and commission. */
    @Transactional(readOnly = true)
    public SummaryDto summary(YearMonth month, Long branchId) {
        requireFeature();
        Long scope = scopeBranch(branchId);
        ZoneId zone = ZoneId.of(gymRepository.findById(TenantContext.getGymId()).map(Gym::getTimezone).orElse("Asia/Kolkata"));
        YearMonth m = month == null ? YearMonth.from(LocalDate.now(clock.withZone(zone))) : month;
        List<Trainer> trainers = trainerRepository.findForStaff(scope);
        Map<Long, Long> sessions = sessionRepository.findBetween(m.atDay(1), m.atEndOfMonth(), scope).stream()
                .filter(s -> s.getTrainerId() != null).collect(Collectors.groupingBy(PtSession::getTrainerId, Collectors.counting()));
        List<MemberPtPackage> sold = memberPackageRepository.findSold(m.atDay(1).atStartOfDay(zone).toInstant(),
                m.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant(), scope);
        Map<Long, List<MemberPtPackage>> soldBy = sold.stream().filter(p -> p.getTrainerId() != null)
                .collect(Collectors.groupingBy(MemberPtPackage::getTrainerId));
        Map<Long, String> branches = branchNames(trainers.stream().map(Trainer::getBranchId).toList());
        List<SummaryRow> rows = trainers.stream().map(t -> {
            List<MemberPtPackage> mine = soldBy.getOrDefault(t.getId(), List.of());
            BigDecimal sales = mine.stream().map(p -> p.getAmount() == null ? BigDecimal.ZERO : p.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal commission = sales.multiply(t.getCommissionPercent()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            return new SummaryRow(t.getId(), t.getName(), branches.get(t.getBranchId()), sessions.getOrDefault(t.getId(), 0L), mine.size(),
                    sales, t.getCommissionPercent(), commission);
        }).sorted(Comparator.comparing(SummaryRow::sessions).reversed().thenComparing(SummaryRow::trainerName)).toList();
        return new SummaryDto(m.toString(), rows, rows.stream().mapToLong(SummaryRow::sessions).sum(),
                sold.stream().map(p -> p.getAmount() == null ? BigDecimal.ZERO : p.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add),
                rows.stream().map(SummaryRow::commission).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** The member's own packages (GET /me/pt-packages); empty when the gym has no personal training. */
    @Transactional(readOnly = true)
    public List<MemberPackageDto> mine() {
        User member = currentMember.user();
        if (!planFeatureGuard.has(member.getGymId(), PlanFeature.PERSONAL_TRAINING)) return List.of();
        return toDtos(memberPackageRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId()), membershipService.today());
    }

    // ── helpers ────────────────────────────────────────────────────────────────────

    private Trainer activeTrainer(Long id) {
        Trainer trainer = tenantGuard.check(trainerRepository.findById(id).orElse(null), Trainer::getGymId);
        if (!Boolean.TRUE.equals(trainer.getActive())) throw invalid("trainerId", "This trainer is not active");
        return trainer;
    }

    private List<MemberPackageDto> toDtos(List<MemberPtPackage> rows, LocalDate today) {
        Map<Long, String> trainers = trainerRepository.findAllById(rows.stream().map(MemberPtPackage::getTrainerId).filter(Objects::nonNull)
                .distinct().toList()).stream().collect(Collectors.toMap(Trainer::getId, Trainer::getName));
        Map<Long, LocalDate> last = new HashMap<>();
        for (MemberPtPackage p : rows) {
            sessionRepository.findByMemberPackageIdOrderBySessionDateDescIdDesc(p.getId()).stream().findFirst()
                    .ifPresent(s -> last.put(p.getId(), s.getSessionDate()));
        }
        return rows.stream().map(p -> new MemberPackageDto(p.getId(), p.getGymId(), p.getMemberId(), p.getPackageId(), p.getPackageName(),
                p.getTrainerId(), trainers.get(p.getTrainerId()), p.getSessionsTotal(), p.getSessionsUsed(),
                p.getSessionsTotal() - p.getSessionsUsed(), p.getStartDate(), p.getEndDate(), p.getAmount(), p.getStatus().name(),
                p.getStatus() == MemberPtPackage.Status.ACTIVE && p.getEndDate().isBefore(today), last.get(p.getId()))).toList();
    }

    private Trainer apply(Trainer t, TrainerRequest r) {
        t.setName(r.name().trim());
        t.setPhone(r.phone() == null || r.phone().isBlank() ? null : r.phone().trim());
        t.setSpeciality(r.speciality() == null || r.speciality().isBlank() ? null : r.speciality().trim());
        t.setCommissionPercent(r.commissionPercent());
        if (r.active() != null) t.setActive(r.active());
        return t;
    }

    private static PtPackage apply(PtPackage p, PackageRequest r) {
        p.setName(r.name().trim());
        p.setSessions(r.sessions());
        p.setValidityDays(r.validityDays());
        p.setPrice(r.price());
        if (r.active() != null) p.setActive(r.active());
        return p;
    }

    private static TrainerDto toDto(Trainer t, String branchName) {
        return new TrainerDto(t.getId(), t.getBranchId(), branchName, t.getName(), t.getPhone(), t.getSpeciality(), t.getCommissionPercent(),
                Boolean.TRUE.equals(t.getActive()));
    }

    private static PackageDto toDto(PtPackage p) {
        return new PackageDto(p.getId(), p.getName(), p.getSessions(), p.getValidityDays(), p.getPrice(), Boolean.TRUE.equals(p.getActive()));
    }

    private Long scopeBranch(Long branchId) {
        if (TenantContext.getRole() == Role.BRANCH_ADMIN) return TenantContext.getBranchId();
        if (branchId != null) branchService.scopedBranch(branchId);
        return branchId;
    }

    private Map<Long, String> branchNames(Collection<Long> ids) {
        return branchRepository.findAllById(ids.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getName, (a, b) -> a));
    }

    private void requireFeature() {
        planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.PERSONAL_TRAINING);
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }

}
