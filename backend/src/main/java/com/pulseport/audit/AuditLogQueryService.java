package com.pulseport.audit;

import com.pulseport.audit.dto.AuditLogDto;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Searchable audit history for the Platform Admin (spec 9.5). */
@Service
@RequiredArgsConstructor
public class AuditLogQueryService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final GymRepository gymRepository;

    /**
     * @param from first day included (platform time zone), or null
     * @param to   last day included (platform time zone), or null
     */
    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> search(Long gymId, String action, LocalDate from, LocalDate to, Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "from must not be after to",
                    List.of(new ApiResponse.FieldErrorItem("from", "Must not be after 'to'")));
        }
        Instant fromInstant = from == null ? null : from.atStartOfDay(PlatformTime.ZONE).toInstant();
        Instant toExclusive = to == null ? null : to.plusDays(1).atStartOfDay(PlatformTime.ZONE).toInstant();

        Page<AuditLog> page = auditLogRepository.findAll(
                AuditLogRepository.filter(gymId, action, fromInstant, toExclusive), pageable);

        Map<Long, String> actorNames = userRepository.findAllById(page.getContent().stream()
                        .map(AuditLog::getActorUserId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, User::getFullName));
        Map<Long, String> gymNames = gymRepository.findAllById(page.getContent().stream()
                        .map(AuditLog::getGymId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Gym::getId, Gym::getName));

        return PageResponse.from(page, page.getContent().stream().map(a -> new AuditLogDto(
                a.getId(), a.getCreatedAt(), a.getAction(), a.getActorUserId(), a.getActorRole(),
                actorNames.get(a.getActorUserId()), a.getGymId(), gymNames.get(a.getGymId()),
                a.getTargetType(), a.getTargetId(), a.getDetails())).toList());
    }
}
