package com.pulseport.platform;

import com.pulseport.buddy.AiProperties;
import com.pulseport.buddy.AiUsageDailyRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.platform.dto.AiUsageReportDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pulse Buddy usage across gyms for the Platform Admin (spec 9.5 GET /platform/ai-usage, M6.1). */
@Service
@RequiredArgsConstructor
public class PlatformAiUsageService {

    static final int DEFAULT_DAYS = 30;
    static final int MAX_RANGE_DAYS = 92;

    private final AiUsageDailyRepository usageRepository;
    private final GymRepository gymRepository;
    private final AiProperties aiProperties;
    private final Clock clock;

    /** [requests, tokens, distinct members, distinct gyms] for one range. */
    public record Totals(long requests, long tokens, long members, long gyms) {}

    /**
     * Defaults: {@code to} today (India time), {@code from} 29 days before {@code to}. The range may be at
     * most {@value #MAX_RANGE_DAYS} days; an unknown gym is 404.
     */
    @Transactional(readOnly = true)
    public AiUsageReportDto report(LocalDate from, LocalDate to, Long gymId) {
        LocalDate end = to != null ? to : PlatformTime.today(clock);
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS - 1L);
        if (start.isAfter(end)) {
            throw rangeError("The end date must be on or after the start date");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_RANGE_DAYS) {
            throw rangeError("Choose a range of at most " + MAX_RANGE_DAYS + " days");
        }
        if (gymId != null && !gymRepository.existsById(gymId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Gym not found");
        }

        Totals totals = totals(start, end, gymId);
        Map<LocalDate, long[]> perDay = new HashMap<>();
        for (Object[] row : usageRepository.byDay(start, end, gymId)) {
            perDay.put(toDate(row[0]), new long[] {number(row[1]), number(row[2])});
        }
        List<AiUsageReportDto.AiUsageDay> days = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            long[] used = perDay.getOrDefault(day, new long[2]);
            days.add(new AiUsageReportDto.AiUsageDay(day, used[0], used[1]));
        }
        List<AiUsageReportDto.AiUsageGym> gyms = usageRepository.byGym(start, end, gymId).stream()
                .map(row -> new AiUsageReportDto.AiUsageGym(number(row[0]), (String) row[1], (String) row[2],
                        GymStatus.valueOf((String) row[3]), number(row[4]), number(row[5]), number(row[6]), toDate(row[7])))
                .toList();
        return new AiUsageReportDto(start, end, gymId, aiProperties.globalDailyCap(),
                new AiUsageReportDto.AiUsageTotals(totals.requests(), totals.tokens(), totals.members(), totals.gyms()), days, gyms);
    }

    /** Totals for [from, to]; a null gymId means every gym. Also used by the platform dashboard. */
    @Transactional(readOnly = true)
    public Totals totals(LocalDate from, LocalDate to, Long gymId) {
        Object[] row = usageRepository.totals(from, to, gymId).get(0);
        return new Totals(number(row[0]), number(row[1]), number(row[2]), number(row[3]));
    }

    private static long number(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    /** Native DATE values arrive as LocalDate or java.sql.Date depending on the driver mapping. */
    private static LocalDate toDate(Object value) {
        if (value == null || value instanceof LocalDate) {
            return (LocalDate) value;
        }
        return ((Date) value).toLocalDate();
    }

    private static BusinessException rangeError(String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem("to", message)));
    }
}
