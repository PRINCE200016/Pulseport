package com.pulseport.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Caffeine cache of gym status for the subscription guard and login. Any service that changes a
 * gym's status must call {@link #evict(Long)} so the change takes effect immediately.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GymStatusCache {

    /** Cached value for a gym id with no row (e.g. hard-deleted while a token is still valid). */
    public static final String NOT_FOUND = "NOT_FOUND";

    private final GymRepository gymRepository;

    private final Cache<Long, String> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5))
            .maximumSize(10_000)
            .build();

    public String getStatus(Long gymId) {
        if (gymId == null) {
            return null;
        }
        return cache.get(gymId, id -> gymRepository.findById(id)
                .map(gym -> gym.getStatus().name())
                .orElse(NOT_FOUND));
    }

    public void evict(Long gymId) {
        if (gymId != null) {
            log.debug("Evicting gym status cache for gymId: {}", gymId);
            cache.invalidate(gymId);
        }
    }

    public void put(Long gymId, String status) {
        if (gymId != null && status != null) {
            cache.put(gymId, status);
        }
    }
}
