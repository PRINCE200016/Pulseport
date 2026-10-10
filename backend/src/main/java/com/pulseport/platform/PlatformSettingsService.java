package com.pulseport.platform;

import com.pulseport.audit.Audited;
import com.pulseport.platform.dto.PlatformSettingsDto;
import com.pulseport.platform.dto.UpdatePlatformSettingsRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/** Global platform configuration (spec 7.3) and the fixed gym registration link (BR-01). */
@Service
public class PlatformSettingsService {

    private final PlatformSettingsRepository platformSettingsRepository;
    private final Clock clock;
    private final String publicBaseUrl;

    public PlatformSettingsService(PlatformSettingsRepository platformSettingsRepository,
                                   Clock clock,
                                   @Value("${app.public-base-url}") String publicBaseUrl) {
        this.platformSettingsRepository = platformSettingsRepository;
        this.clock = clock;
        this.publicBaseUrl = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
    }

    @Transactional(readOnly = true)
    public PlatformSettingsDto get() {
        return toDto(platformSettingsRepository.current());
    }

    @Transactional
    @Audited(action = "SETTINGS_UPDATED", targetType = "PLATFORM_SETTINGS",
            details = "{gracePeriodDays: #request.gracePeriodDays(), deletionRetentionDays: #request.deletionRetentionDays(), "
                    + "chatRetentionDays: #request.chatRetentionDays()}")
    public PlatformSettingsDto update(UpdatePlatformSettingsRequest request) {
        PlatformSettings settings = platformSettingsRepository.current();
        settings.setGracePeriodDays(request.gracePeriodDays());
        settings.setDeletionRetentionDays(request.deletionRetentionDays());
        settings.setChatRetentionDays(request.chatRetentionDays());
        settings.setUpdatedAt(Instant.now(clock));
        return toDto(platformSettingsRepository.save(settings));
    }

    /** URL encoded in the platform registration QR; opens the frontend gym registration page. */
    @Transactional(readOnly = true)
    public String registrationUrl() {
        return registrationUrl(platformSettingsRepository.current());
    }

    private String registrationUrl(PlatformSettings settings) {
        return publicBaseUrl + "/register-gym/" + settings.getGymRegistrationToken();
    }

    private PlatformSettingsDto toDto(PlatformSettings settings) {
        return new PlatformSettingsDto(settings.getGracePeriodDays(), settings.getDeletionRetentionDays(),
                settings.getChatRetentionDays(), registrationUrl(settings), settings.getUpdatedAt());
    }
}
