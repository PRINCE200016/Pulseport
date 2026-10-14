package com.pulseport.branding;

import com.pulseport.audit.Audited;
import com.pulseport.common.ApiResponse;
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

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Gym logo (spec 11.7, M6.3): the Gym Owner uploads a PNG, JPEG or WebP of at most
 * {@link #MAX_BYTES}; the type is taken from the file's first bytes, never from its name or the
 * declared content type, and SVG is refused (it can carry scripts). The image goes to Cloudinary
 * under a fixed public id per gym, and the gym row keeps only the HTTPS URL (D19). The upload runs
 * before the database update and the removal from storage after it; neither holds a database
 * connection or transaction while waiting for the provider.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GymLogoService {

    public static final int MAX_BYTES = 1024 * 1024;

    enum ImageType {
        PNG("image/png"), JPEG("image/jpeg"), WEBP("image/webp");

        final String mediaType;

        ImageType(String mediaType) {
            this.mediaType = mediaType;
        }
    }

    private final GymRepository gymRepository;
    private final ImageStorage imageStorage;

    static String publicId(Long gymId) {
        return "gyms/" + gymId + "/logo";
    }

    @Audited(action = "GYM_LOGO_UPDATED", targetType = "GYM", targetId = "#result.id()", gymId = "#result.id()",
            details = "{logoUrl: #result.logoUrl()}")
    public GymProfileDto upload(MultipartFile file) {
        Long gymId = TenantContext.getGymId();
        byte[] bytes = read(file);
        ImageType type = detect(bytes).orElseThrow(() -> invalid("Upload a PNG, JPEG or WebP image"));
        String url;
        try {
            url = imageStorage.upload(publicId(gymId), bytes, type.mediaType);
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

    private static byte[] read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw invalid("Choose an image file");
        }
        if (file.getSize() > MAX_BYTES) {
            throw invalid("The image must be at most 1 MB");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw invalid("The file could not be read");
        }
    }

    /** The image type from its signature bytes. */
    static Optional<ImageType> detect(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return Optional.of(ImageType.PNG);
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of(ImageType.JPEG);
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return Optional.of(ImageType.WEBP);
        }
        return Optional.empty();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, message, List.of(new ApiResponse.FieldErrorItem("file", message)));
    }
}
