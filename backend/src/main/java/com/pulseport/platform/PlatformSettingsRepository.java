package com.pulseport.platform;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PlatformSettingsRepository extends JpaRepository<PlatformSettings, Long> {

    Optional<PlatformSettings> findByGymRegistrationToken(String token);

    /** The single platform settings row (seeded by V2). */
    default PlatformSettings current() {
        return findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("platform_settings row is missing"));
    }
}
