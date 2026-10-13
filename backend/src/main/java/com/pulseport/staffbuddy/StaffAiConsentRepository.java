package com.pulseport.staffbuddy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** One row per staff user who agreed that Google processes their Pulsy questions (D38). */
@Repository
public interface StaffAiConsentRepository extends JpaRepository<StaffAiConsent, Long> {

    @Modifying
    @Query(value = "INSERT INTO staff_ai_consents (user_id) VALUES (:userId) ON CONFLICT (user_id) DO NOTHING", nativeQuery = true)
    int give(@Param("userId") Long userId);

    @Modifying
    @Query(value = "DELETE FROM staff_ai_consents WHERE user_id = :userId", nativeQuery = true)
    int withdraw(@Param("userId") Long userId);
}
