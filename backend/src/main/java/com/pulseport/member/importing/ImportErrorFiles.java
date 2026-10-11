package com.pulseport.member.importing;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Error files of recent imports, kept in memory for one hour and never in the database (D19).
 * Each file belongs to one gym; another gym gets nothing back.
 */
@Component
public class ImportErrorFiles {

    record Stored(Long gymId, byte[] content) {}

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Cache<String, Stored> files = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(1))
            .maximumSize(200)
            .build();

    public String put(Long gymId, byte[] content) {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        String id = HexFormat.of().formatHex(bytes);
        files.put(id, new Stored(gymId, content));
        return id;
    }

    public Optional<byte[]> get(String id, Long gymId) {
        Stored stored = id == null ? null : files.getIfPresent(id);
        return stored != null && stored.gymId().equals(gymId) ? Optional.of(stored.content()) : Optional.empty();
    }
}
