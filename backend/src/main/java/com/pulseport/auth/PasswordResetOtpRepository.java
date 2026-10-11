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
public interface PasswordResetOtpRepository extends JpaRepository<PasswordResetOtp, Long> {

    /**
     * Latest unused OTP, row-locked so concurrent reset attempts cannot both pass the attempt check
     * or both consume the same code.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM PasswordResetOtp o WHERE LOWER(o.email) = LOWER(:email) AND o.usedAt IS NULL ORDER BY o.createdAt DESC, o.id DESC LIMIT 1")
    Optional<PasswordResetOtp> findTopUnusedByEmail(@Param("email") String email);

    /** Called on every new forgot-password request: earlier unused codes stop working immediately. */
    @Modifying
    @Query("UPDATE PasswordResetOtp o SET o.usedAt = :now WHERE LOWER(o.email) = LOWER(:email) AND o.usedAt IS NULL")
    int invalidateAllUnusedByEmail(@Param("email") String email, @Param("now") Instant now);

    /** Daily cleanup: rows that expired before the cutoff can never be used again. */
    @Modifying
    @Query("DELETE FROM PasswordResetOtp t WHERE t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
