package com.pulseport.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface SetPasswordTokenRepository extends JpaRepository<SetPasswordToken, Long> {

    /** Locks the row so two requests with the same link cannot both use it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM SetPasswordToken t WHERE t.tokenHash = :hash")
    Optional<SetPasswordToken> findByTokenHashForUpdate(@Param("hash") String hash);

    /** Marks every unused link of the user as used, so only the newest link works. */
    @Modifying
    @Query("UPDATE SetPasswordToken t SET t.usedAt = :now WHERE t.userId = :userId AND t.usedAt IS NULL")
    int retireUnused(@Param("userId") Long userId, @Param("now") Instant now);

    /** Daily cleanup: rows that expired before the cutoff can never be used again. */
    @Modifying
    @Query("DELETE FROM SetPasswordToken t WHERE t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
