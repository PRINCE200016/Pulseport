package com.pulseport.enquiry;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TrialVisitRepository extends JpaRepository<TrialVisit, Long> {

    /** Native: the public check-in has no tenant context. */
    @Query(value = "SELECT * FROM trial_visits WHERE enquiry_id = :enquiryId AND visit_date = :date", nativeQuery = true)
    Optional<TrialVisit> findOnDay(@Param("enquiryId") Long enquiryId, @Param("date") LocalDate date);

    @Query(value = "SELECT * FROM trial_visits WHERE gym_id = :gymId AND enquiry_id = :enquiryId ORDER BY visit_date DESC",
            nativeQuery = true)
    List<TrialVisit> findOfEnquiry(@Param("gymId") Long gymId, @Param("enquiryId") Long enquiryId);
}
