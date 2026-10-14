package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.datarights.GymPurgeService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymAction;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.GymStatus;
import com.pulseport.gym.GymStatusService;
import com.pulseport.platform.dto.GymDeletedDto;
import com.pulseport.platform.dto.GymDeletionStatusDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Gym deletion (spec 4.9, M6.2): schedule (gym must be BLOCKED; data is deleted after
 * deletion_retention_days), cancel (back to BLOCKED) and immediate hard delete with the gym's exact
 * name as confirmation (only from DELETION_SCHEDULED, so the block, export and schedule steps always
 * come first). Status changes go through {@link GymStatusService} (D10), which audits them and
 * evicts the status cache; the daily job does the same for gyms whose retention is over.
 */
@Service
@RequiredArgsConstructor
public class GymDeletionService {

    private final GymRepository gymRepository;
    private final GymStatusService gymStatusService;
    private final GymPurgeService gymPurgeService;
    private final PlatformSettingsRepository platformSettingsRepository;
    private final PlatformTransactionManager transactionManager;

    @Transactional
    public GymDeletionStatusDto schedule(Long gymId, String note) {
        Gym gym = gymStatusService.transition(gymId, GymAction.SCHEDULE_DELETION, note);
        return GymDeletionStatusDto.from(gym, dueAt(gym));
    }

    @Transactional
    public GymDeletionStatusDto cancel(Long gymId, String note) {
        Gym gym = gymStatusService.transition(gymId, GymAction.CANCEL_DELETION, note);
        return GymDeletionStatusDto.from(gym, null);
    }

    /** When the daily job will delete a scheduled gym's data; null unless DELETION_SCHEDULED. */
    public Instant dueAt(Gym gym) {
        if (gym.getStatus() != GymStatus.DELETION_SCHEDULED || gym.getDeletionScheduledAt() == null) {
            return null;
        }
        return gym.getDeletionScheduledAt().plus(Duration.ofDays(platformSettingsRepository.current().getDeletionRetentionDays()));
    }

    /**
     * Deletes the gym now. The status change commits first (users are locked out at once), then the
     * data is purged in batches; if the purge is interrupted, the next daily job finishes it.
     *
     * @throws BusinessException INVALID_STATUS_TRANSITION unless DELETION_SCHEDULED; VALIDATION_ERROR
     *                           when confirmName is not the gym's exact name
     */
    public GymDeletedDto deleteNow(Long gymId, String confirmName) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.executeWithoutResult(status -> {
            Gym gym = gymRepository.findByIdForUpdate(gymId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
            if (gym.getStatus() != GymStatus.DELETION_SCHEDULED) {
                throw new BusinessException(ErrorCode.INVALID_STATUS_TRANSITION,
                        "Only a gym scheduled for deletion can be deleted; it is " + gym.getStatus());
            }
            if (confirmName == null || !confirmName.trim().equals(gym.getName().trim())) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "The name does not match the gym's name",
                        List.of(new ApiResponse.FieldErrorItem("confirmName", "Type the gym's exact name")));
            }
            gymStatusService.transition(gymId, GymAction.DELETE, null, Map.of("mode", "MANUAL"));
        });
        Map<String, Integer> rows = gymPurgeService.purge(gymId);
        Gym gym = gymRepository.findById(gymId).orElseThrow();
        return GymDeletedDto.from(gym, rows);
    }
}
