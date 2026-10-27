package com.pulseport.classes;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.classes.dto.ClassDtos.BookingDto;
import com.pulseport.classes.dto.ClassDtos.ClassDto;
import com.pulseport.classes.dto.ClassDtos.ClassRequest;
import com.pulseport.classes.dto.ClassDtos.OccurrenceDto;
import com.pulseport.classes.dto.ClassDtos.RosterDto;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.BranchStatus;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.member.CurrentMember;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.FreezeService;
import com.pulseport.membership.MemberCoverage;
import com.pulseport.membership.MemberMembership;
import com.pulseport.membership.MemberMembershipRepository;
import com.pulseport.membership.MembershipFreezeEvents;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import com.pulseport.training.Trainer;
import com.pulseport.training.TrainerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Classes and slot booking (M7.6, feature CLASSES). Staff keep a weekly schedule per branch;
 * members with a current membership book an occurrence up to {@link #BOOK_AHEAD_DAYS} days ahead at
 * branches their plan covers. A full class puts the booking on the waitlist; a cancellation (until
 * {@link #CANCEL_CUTOFF_HOURS} hours before the start) promotes the first waitlisted member, who is
 * notified in the app.
 */
@Service
@RequiredArgsConstructor
public class ClassService {

    public static final int BOOK_AHEAD_DAYS = 7;
    public static final int CANCEL_CUTOFF_HOURS = 2;

    private final GymClassRepository classRepository;
    private final ClassBookingRepository bookingRepository;
    private final TrainerRepository trainerRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final UserRepository userRepository;
    private final MemberMembershipRepository memberMembershipRepository;
    private final MembershipPlanRepository membershipPlanRepository;
    private final FreezeService freezeService;
    private final CurrentMember currentMember;
    private final NotificationService notificationService;
    private final PlanFeatureGuard planFeatureGuard;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    // ── staff: schedule ────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ClassDto> classes(Long branchId) {
        requireFeature(TenantContext.getGymId());
        List<GymClass> rows = classRepository.findForStaff(scopeBranch(branchId));
        return toDtos(rows);
    }

    @Transactional
    @Audited(action = "CLASS_CREATED", targetType = "CLASS", targetId = "#result.id()", details = "{name: #result.name()}")
    public ClassDto create(ClassRequest request) {
        requireFeature(TenantContext.getGymId());
        Long branchId = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : request.branchId();
        if (branchId == null) throw invalid("branchId", "Choose a branch");
        if (request.branchId() != null && !request.branchId().equals(branchId)) throw new BusinessException(ErrorCode.NOT_FOUND, "Branch not found");
        Branch branch = branchService.scopedBranch(branchId);
        GymClass saved = classRepository.save(apply(GymClass.builder().gymId(branch.getGymId()).branchId(branch.getId())
                .createdAt(Instant.now(clock)).build(), request));
        return toDtos(List.of(saved)).get(0);
    }

    @Transactional
    @Audited(action = "CLASS_UPDATED", targetType = "CLASS", targetId = "#id", details = "{name: #result.name(), active: #result.active()}")
    public ClassDto update(Long id, ClassRequest request) {
        requireFeature(TenantContext.getGymId());
        GymClass c = tenantGuard.check(classRepository.findById(id).orElse(null), GymClass::getGymId, GymClass::getBranchId);
        return toDtos(List.of(apply(c, request))).get(0);
    }

    /** The next 7 days of occurrences from {@code from} (default today) with booked and waitlist counts. */
    @Transactional(readOnly = true)
    public List<OccurrenceDto> week(LocalDate from, Long branchId) {
        Long gymId = TenantContext.getGymId();
        requireFeature(gymId);
        ZoneId zone = zone(gymId);
        LocalDate start = from == null ? LocalDate.now(clock.withZone(zone)) : from;
        List<GymClass> classes = classRepository.findForStaff(scopeBranch(branchId)).stream().filter(c -> Boolean.TRUE.equals(c.getActive())).toList();
        return occurrences(classes, start, start.plusDays(BOOK_AHEAD_DAYS - 1L), null, zone, false);
    }

    @Transactional(readOnly = true)
    public RosterDto roster(Long classId, LocalDate date) {
        requireFeature(TenantContext.getGymId());
        GymClass c = tenantGuard.check(classRepository.findById(classId).orElse(null), GymClass::getGymId, GymClass::getBranchId);
        requireOccursOn(c, date);
        ZoneId zone = zone(c.getGymId());
        OccurrenceDto occurrence = occurrences(List.of(c), date, date, null, zone, false).get(0);
        List<ClassBooking> live = bookingRepository.findLive(c.getId(), date);
        Map<Long, User> members = userRepository.findAllById(live.stream().map(ClassBooking::getMemberId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        List<BookingDto> rows = new ArrayList<>();
        int waitPosition = 0;
        for (ClassBooking b : live) {
            if (b.getStatus() == ClassBooking.Status.WAITLISTED) waitPosition++;
            rows.add(toDto(b, c, members.get(b.getMemberId()), b.getStatus() == ClassBooking.Status.WAITLISTED ? waitPosition : 0));
        }
        return new RosterDto(occurrence, rows);
    }

    /** Marks a booking ATTENDED or NO_SHOW once the class has started (BOOKED undoes the mark). */
    @Transactional
    @Audited(action = "CLASS_ATTENDANCE_MARKED", targetType = "CLASS_BOOKING", targetId = "#id", gymId = "#result.gymId()",
            details = "{status: #result.status()}")
    public BookingDto mark(Long id, String status) {
        requireFeature(TenantContext.getGymId());
        ClassBooking b = tenantGuard.check(bookingRepository.findById(id).orElse(null), ClassBooking::getGymId, ClassBooking::getBranchId);
        ClassBooking.Status next;
        try {
            next = ClassBooking.Status.valueOf(status);
        } catch (IllegalArgumentException e) {
            throw invalid("status", "Use ATTENDED, NO_SHOW or BOOKED");
        }
        if (!(next == ClassBooking.Status.ATTENDED || next == ClassBooking.Status.NO_SHOW || next == ClassBooking.Status.BOOKED)
                || !b.holdsSpot()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Only booked places can be marked");
        }
        GymClass c = classRepository.findById(b.getClassId()).orElseThrow();
        ZoneId zone = zone(c.getGymId());
        if (LocalDateTime.of(b.getClassDate(), c.getStartTime()).atZone(zone).toInstant().isAfter(Instant.now(clock))) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "Mark attendance after the class has started");
        }
        b.setStatus(next);
        return toDto(b, c, userRepository.findById(b.getMemberId()).orElse(null), 0);
    }

    // ── members ────────────────────────────────────────────────────────────────────

    /** The member's next 7 days at the branches their membership covers, with their own bookings. */
    @Transactional(readOnly = true)
    public List<OccurrenceDto> mySchedule() {
        User member = currentMember.user();
        requireFeature(member.getGymId());
        ZoneId zone = zone(member.getGymId());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        List<GymClass> classes = classRepository.findActiveAt(reachableBranches(member, today));
        return occurrences(classes, today, today.plusDays(BOOK_AHEAD_DAYS - 1L), member.getId(), zone, true);
    }

    @Transactional
    public BookingDto book(Long classId, LocalDate date) {
        User member = currentMember.user();
        requireFeature(member.getGymId());
        GymClass c = classRepository.lockById(classId).filter(x -> x.getGymId().equals(member.getGymId()) && Boolean.TRUE.equals(x.getActive()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Class not found"));
        ZoneId zone = zone(member.getGymId());
        LocalDate today = LocalDate.now(clock.withZone(zone));
        requireOccursOn(c, date);
        if (date.isAfter(today.plusDays(BOOK_AHEAD_DAYS - 1L)) || startsAt(c, date, zone).isBefore(Instant.now(clock))) {
            throw invalid("date", "Book a class that has not started, up to 7 days ahead");
        }
        if (!reachableBranches(member, date).contains(c.getBranchId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Your membership does not cover this class on that date");
        }
        freezeService.frozenOn(member.getId(), date).ifPresent(f -> {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "The membership is frozen on that date");
        });
        List<ClassBooking> live = bookingRepository.findLive(c.getId(), date);
        if (live.stream().anyMatch(b -> b.getMemberId().equals(member.getId()))) {
            throw new BusinessException(ErrorCode.DUPLICATE, "You have already booked this class");
        }
        long taken = live.stream().filter(ClassBooking::holdsSpot).count();
        ClassBooking saved = bookingRepository.save(ClassBooking.builder().gymId(c.getGymId()).branchId(c.getBranchId()).classId(c.getId())
                .memberId(member.getId()).classDate(date)
                .status(taken < c.getCapacity() ? ClassBooking.Status.BOOKED : ClassBooking.Status.WAITLISTED)
                .createdAt(Instant.now(clock)).build());
        int position = saved.getStatus() == ClassBooking.Status.WAITLISTED
                ? (int) live.stream().filter(b -> b.getStatus() == ClassBooking.Status.WAITLISTED).count() + 1 : 0;
        return toDto(saved, c, member, position);
    }

    /** Cancels the member's booking until the cut-off; a freed spot goes to the first on the waitlist. */
    @Transactional
    public BookingDto cancel(Long bookingId) {
        User member = currentMember.user();
        ClassBooking b = bookingRepository.findById(bookingId).filter(x -> x.getMemberId().equals(member.getId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Booking not found"));
        GymClass c = classRepository.lockById(b.getClassId()).orElseThrow();
        if (!(b.getStatus() == ClassBooking.Status.BOOKED || b.getStatus() == ClassBooking.Status.WAITLISTED)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION, "This booking can no longer be cancelled");
        }
        ZoneId zone = zone(c.getGymId());
        boolean hadSpot = b.getStatus() == ClassBooking.Status.BOOKED;
        if (hadSpot && Instant.now(clock).isAfter(startsAt(c, b.getClassDate(), zone).minusSeconds(CANCEL_CUTOFF_HOURS * 3600L))) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "Bookings can be cancelled until %d hours before the class".formatted(CANCEL_CUTOFF_HOURS));
        }
        b.setStatus(ClassBooking.Status.CANCELLED);
        b.setCancelledAt(Instant.now(clock));
        if (hadSpot) {
            bookingRepository.findLive(c.getId(), b.getClassDate()).stream()
                    .filter(x -> x.getStatus() == ClassBooking.Status.WAITLISTED).findFirst()
                    .ifPresent(next -> promote(next, c));
        }
        return toDto(b, c, member, 0);
    }

    /**
     * A freeze was saved (Round 1 #5, D67): the member's bookings for classes inside the freeze are
     * cancelled whatever the cancel cut-off, each freed spot goes to the first on the waitlist, and
     * the member gets one notification. Runs in the freeze transaction.
     */
    @EventListener
    public void onFrozen(MembershipFreezeEvents.Frozen frozen) {
        List<ClassBooking> open = bookingRepository.findOpenOfMember(frozen.gymId(), frozen.memberId(), frozen.startDate(),
                frozen.endDate());
        if (open.isEmpty()) return;
        Instant now = Instant.now(clock);
        for (ClassBooking b : open) {
            GymClass c = classRepository.lockOfGym(frozen.gymId(), b.getClassId()).orElseThrow();
            boolean hadSpot = b.getStatus() == ClassBooking.Status.BOOKED;
            b.setStatus(ClassBooking.Status.CANCELLED);
            b.setCancelledAt(now);
            bookingRepository.saveAndFlush(b);
            if (hadSpot) {
                bookingRepository.findWaitlist(frozen.gymId(), c.getId(), b.getClassDate()).stream().findFirst()
                        .ifPresent(next -> promote(next, c));
            }
        }
        int count = open.size();
        userRepository.findById(frozen.memberId()).ifPresent(m -> notificationService.notify(m, NotificationType.CLASS_BOOKING_CANCELLED,
                count == 1 ? "Class booking cancelled" : "Class bookings cancelled",
                "Your membership is frozen from %s to %s, so %d class booking%s in that time %s cancelled. Book again after the freeze."
                        .formatted(frozen.startDate(), frozen.endDate(), count, count == 1 ? "" : "s", count == 1 ? "was" : "were"),
                "CLASS_FREEZE:" + frozen.freezeId(), false));
    }

    // ── helpers ────────────────────────────────────────────────────────────────────

    private void promote(ClassBooking next, GymClass c) {
        next.setStatus(ClassBooking.Status.BOOKED);
        userRepository.findById(next.getMemberId()).ifPresent(m -> notificationService.notify(m, NotificationType.CLASS_SPOT_CONFIRMED,
                "You got a spot in " + c.getName(),
                "A place opened up in %s on %s at %s. You are booked.".formatted(c.getName(), next.getClassDate(), c.getStartTime()),
                "CLASS_SPOT:" + next.getId(), false));
    }

    /** Branches the member may book at on the date: none without cover; all branches with an all-branches plan. */
    private Set<Long> reachableBranches(User member, LocalDate date) {
        MemberMembership current = MemberCoverage.of(memberMembershipRepository.findByMemberIdOrderByStartDateDescIdDesc(member.getId()), date)
                .current();
        if (current == null) return Set.of();
        boolean all = membershipPlanRepository.findById(current.getPlanId()).map(p -> p.getAccessType() == AccessType.ALL_BRANCHES).orElse(false);
        if (!all) return member.getBranchId() == null ? Set.of() : Set.of(member.getBranchId());
        return branchRepository.findAll().stream().filter(b -> b.getGymId().equals(member.getGymId()) && b.getStatus() == BranchStatus.ACTIVE)
                .map(Branch::getId).collect(Collectors.toSet());
    }

    private List<OccurrenceDto> occurrences(List<GymClass> classes, LocalDate from, LocalDate to, Long memberId, ZoneId zone, boolean upcomingOnly) {
        if (classes.isEmpty()) return List.of();
        List<ClassBooking> live = bookingRepository.findLiveBetween(classes.stream().map(GymClass::getId).toList(), from, to);
        Map<Long, String> trainers = trainerNames(classes.stream().map(GymClass::getTrainerId).toList());
        Map<Long, String> branches = branchNames(classes.stream().map(GymClass::getBranchId).toList());
        Instant now = Instant.now(clock);
        List<OccurrenceDto> out = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            for (GymClass c : classes) {
                if (c.getDayOfWeek() != d.getDayOfWeek().getValue()) continue;
                Instant start = startsAt(c, d, zone);
                if (upcomingOnly && start.isBefore(now)) continue;
                LocalDate date = d;
                List<ClassBooking> mine = live.stream().filter(b -> b.getClassId().equals(c.getId()) && b.getClassDate().equals(date)).toList();
                ClassBooking own = memberId == null ? null : mine.stream().filter(b -> b.getMemberId().equals(memberId)).findFirst().orElse(null);
                boolean canCancel = own != null && (own.getStatus() == ClassBooking.Status.WAITLISTED
                        || (own.getStatus() == ClassBooking.Status.BOOKED && now.isBefore(start.minusSeconds(CANCEL_CUTOFF_HOURS * 3600L))));
                out.add(new OccurrenceDto(c.getId(), c.getName(), c.getBranchId(), branches.get(c.getBranchId()), trainers.get(c.getTrainerId()), d,
                        c.getStartTime(), c.getDurationMinutes(), c.getCapacity(), (int) mine.stream().filter(ClassBooking::holdsSpot).count(),
                        (int) mine.stream().filter(b -> b.getStatus() == ClassBooking.Status.WAITLISTED).count(),
                        own == null ? null : own.getId(), own == null ? null : own.getStatus().name(), canCancel));
            }
        }
        out.sort(Comparator.comparing(OccurrenceDto::date).thenComparing(OccurrenceDto::startTime));
        return out;
    }

    private static Instant startsAt(GymClass c, LocalDate date, ZoneId zone) {
        return LocalDateTime.of(date, c.getStartTime()).atZone(zone).toInstant();
    }

    private static void requireOccursOn(GymClass c, LocalDate date) {
        if (date == null || c.getDayOfWeek() != date.getDayOfWeek().getValue()) {
            throw invalid("date", "This class does not run on that day");
        }
    }

    private GymClass apply(GymClass c, ClassRequest r) {
        if (r.trainerId() != null) {
            Trainer trainer = trainerRepository.findById(r.trainerId()).filter(t -> t.getGymId().equals(c.getGymId()))
                    .orElseThrow(() -> invalid("trainerId", "Choose a trainer of this gym"));
            c.setTrainerId(trainer.getId());
        } else {
            c.setTrainerId(null);
        }
        c.setName(r.name().trim());
        c.setDayOfWeek(r.dayOfWeek());
        c.setStartTime(r.startTime().withSecond(0).withNano(0));
        c.setDurationMinutes(r.durationMinutes());
        c.setCapacity(r.capacity());
        if (r.active() != null) c.setActive(r.active());
        return c;
    }

    private List<ClassDto> toDtos(List<GymClass> rows) {
        Map<Long, String> trainers = trainerNames(rows.stream().map(GymClass::getTrainerId).toList());
        Map<Long, String> branches = branchNames(rows.stream().map(GymClass::getBranchId).toList());
        return rows.stream().map(c -> new ClassDto(c.getId(), c.getBranchId(), branches.get(c.getBranchId()), c.getName(), c.getTrainerId(),
                trainers.get(c.getTrainerId()), c.getDayOfWeek(), c.getStartTime(), c.getDurationMinutes(), c.getCapacity(),
                Boolean.TRUE.equals(c.getActive()))).toList();
    }

    private static BookingDto toDto(ClassBooking b, GymClass c, User member, int position) {
        return new BookingDto(b.getId(), b.getGymId(), c.getId(), c.getName(), b.getMemberId(), member == null ? null : member.getFullName(),
                member == null ? null : member.getUserCode(), b.getClassDate(), b.getStatus().name(), position);
    }

    private Map<Long, String> trainerNames(Collection<Long> ids) {
        return trainerRepository.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList()).stream()
                .collect(Collectors.toMap(Trainer::getId, Trainer::getName));
    }

    private Map<Long, String> branchNames(Collection<Long> ids) {
        return branchRepository.findAllById(ids.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(Branch::getId, Branch::getName, (a, b) -> a));
    }

    private Long scopeBranch(Long branchId) {
        if (TenantContext.getRole() == Role.BRANCH_ADMIN) return TenantContext.getBranchId();
        if (branchId != null) branchService.scopedBranch(branchId);
        return branchId;
    }

    private ZoneId zone(Long gymId) {
        return ZoneId.of(gymRepository.findById(gymId).map(Gym::getTimezone).orElse("Asia/Kolkata"));
    }

    private void requireFeature(Long gymId) {
        planFeatureGuard.require(gymId, PlanFeature.CLASSES);
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem(field, message)));
    }
}
