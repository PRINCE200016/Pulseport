package com.pulseport.platform;

import com.pulseport.common.PlatformTime;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymSubscriptionRepository;
import com.pulseport.gym.SubscriptionStatus;
import com.pulseport.platform.dto.PlatformDashboardDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Figures for the Platform Admin dashboard, including gyms nobody has logged in to for 14 days. */
@Service
@RequiredArgsConstructor
public class PlatformDashboardService {

    static final int RENEWAL_WINDOW_DAYS = 15;
    static final int INACTIVE_AFTER_DAYS = 14;
    static final int INACTIVE_LIST_SIZE = 10;
    /** Registrations that were never customers, and removed gyms. The status breakdown still lists them. */
    static final Set<GymStatus> NOT_COUNTED_IN_TOTAL = EnumSet.of(GymStatus.DELETED, GymStatus.REJECTED);

    private final GymRepository gymRepository;
    private final GymSubscriptionRepository gymSubscriptionRepository;
    private final GymSubscriptionService gymSubscriptionService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PlatformDashboardDto dashboard() {
        Map<GymStatus, Long> counts = new EnumMap<>(GymStatus.class);
        for (GymStatus status : GymStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : gymRepository.countByStatus()) {
            counts.put((GymStatus) row[0], ((Number) row[1]).longValue());
        }
        long total = counts.entrySet().stream()
                .filter(e -> !NOT_COUNTED_IN_TOTAL.contains(e.getKey()))
                .mapToLong(Map.Entry::getValue).sum();

        LocalDate today = PlatformTime.today(clock);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate yearStart = today.withDayOfYear(1);
        PlatformDashboardDto.Revenue revenue = new PlatformDashboardDto.Revenue(
                paidBetween(monthStart, monthStart.plusMonths(1)),
                paidBetween(yearStart, yearStart.plusYears(1)),
                "INR");

        Instant inactiveSince = Instant.now(clock).minus(Duration.ofDays(INACTIVE_AFTER_DAYS));
        List<PlatformDashboardDto.InactiveGym> inactive = gymRepository.findInactiveSince(inactiveSince, INACTIVE_LIST_SIZE)
                .stream().map(row -> new PlatformDashboardDto.InactiveGym(((Number) row[0]).longValue(), (String) row[1],
                        (String) row[2], toInstant(row[3]))).toList();
        return new PlatformDashboardDto(new LinkedHashMap<>(counts), total, counts.get(GymStatus.PENDING), revenue,
                gymSubscriptionService.countRenewalsDue(RENEWAL_WINDOW_DAYS), today,
                gymRepository.countInactiveSince(inactiveSince), inactive);
    }

    /** Native TIMESTAMPTZ values arrive as Instant, OffsetDateTime or Timestamp depending on the driver mapping. */
    private static Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        return ((Timestamp) value).toInstant();
    }

    private BigDecimal paidBetween(LocalDate fromInclusive, LocalDate toExclusive) {
        Instant from = fromInclusive.atStartOfDay(PlatformTime.ZONE).toInstant();
        Instant to = toExclusive.atStartOfDay(PlatformTime.ZONE).toInstant();
        return gymSubscriptionRepository.sumAmountPaid(SubscriptionStatus.CANCELLED, from, to);
    }
}
