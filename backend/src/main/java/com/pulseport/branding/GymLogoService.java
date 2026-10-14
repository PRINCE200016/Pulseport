package com.pulseport.branding;

import com.pulseport.audit.Audited;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.datarights.GymPurgeService;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.dto.GymProfileDto;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Optional;

/**
 * Gym logo (spec 11.7, M6.3): the Gym Owner uploads an image checked by {@link ImageUploads}. It
 * goes to Cloudinary under a fixed public id per gym, and the gym row keeps only the HTTPS URL (D19). The upload runs
 * before the database update and the removal from storage after it; neither holds a database
 * connection or transaction while waiting for the provider.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GymLogoService {

    private final GymRepository gymRepository;
    private final ImageStorage imageStorage;

    static String publicId(Long gymId) {
        return "gyms/" + gymId + "/logo";
    }

    @Audited(action = "GYM_LOGO_UPDATED", targetType = "GYM", targetId = "#result.id()", gymId = "#result.id()",
            details = "{logoUrl: #result.logoUrl()}")
    public GymProfileDto upload(MultipartFile file) {
        Long gymId = TenantContext.getGymId();
        ImageUploads.Image image = ImageUploads.check(file);
        String url;
        try {
            url = imageStorage.upload(publicId(gymId), image.bytes(), image.type().mediaType);
        } catch (ImageStorage.ImageStorageException e) {
            log.warn("Logo upload for gym {} failed: {}", gymId, e.getMessage());
            throw new BusinessException(ErrorCode.STORAGE_UNAVAILABLE, "The logo could not be stored. Please try again later");
        }
        Gym gym = ownGym();
        gym.setLogoUrl(url);
        return GymProfileDto.from(gymRepository.save(gym));
    }

    @Audited(action = "GYM_LOGO_REMOVED", targetType = "GYM", targetId = "#result.id()", gymId = "#result.id()")
    public GymProfileDto remove() {
        Gym gym = ownGym();
        if (gym.getLogoUrl() != null) {
            gym.setLogoUrl(null);
            gymRepository.save(gym);
            deleteQuietly(gym.getId());
        }
        return GymProfileDto.from(gym);
    }

    /** A purged gym's logo goes too (M6.2 hard delete); a storage failure is only logged. */
    @EventListener
    public void onGymPurged(GymPurgeService.GymPurged event) {
        deleteQuietly(event.gymId());
    }

    private void deleteQuietly(Long gymId) {
        if (!imageStorage.configured()) {
            return;
        }
        try {
            imageStorage.delete(publicId(gymId));
        } catch (RuntimeException e) {
            log.warn("Logo of gym {} was not deleted from image storage: {}", gymId, e.getMessage());
        }
    }

    private Gym ownGym() {
        Long gymId = TenantContext.getGymId();
        return (gymId == null ? Optional.<Gym>empty() : gymRepository.findById(gymId))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
    }
}
