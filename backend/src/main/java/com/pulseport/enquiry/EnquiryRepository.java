package com.pulseport.enquiry;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface EnquiryRepository extends JpaRepository<Enquiry, Long> {

    /**
     * Staff list (tenant and branch filters apply). {@code q} is "" for no search; with
     * {@code anyDate} false only follow-ups between {@code from} and {@code to} match.
     */
    @Query("SELECT e FROM Enquiry e WHERE (:branchId IS NULL OR e.branchId = :branchId) AND e.status IN :statuses "
            + "AND (:q = '' OR LOWER(e.name) LIKE :qLike OR e.phone LIKE :qLike) "
            + "AND (:anyDate = TRUE OR (e.nextFollowUp IS NOT NULL AND e.nextFollowUp BETWEEN :from AND :to))")
    Page<Enquiry> search(@Param("branchId") Long branchId, @Param("statuses") Collection<EnquiryStatus> statuses,
                         @Param("q") String q, @Param("qLike") String qLike, @Param("anyDate") boolean anyDate,
                         @Param("from") LocalDate from, @Param("to") LocalDate to, Pageable pageable);

    @Query("SELECT e.status, COUNT(e) FROM Enquiry e WHERE (:branchId IS NULL OR e.branchId = :branchId) GROUP BY e.status")
    List<Object[]> countByStatus(@Param("branchId") Long branchId);

    @Query("SELECT COUNT(e) FROM Enquiry e WHERE (:branchId IS NULL OR e.branchId = :branchId) "
            + "AND e.status IN :open AND e.nextFollowUp IS NOT NULL AND e.nextFollowUp BETWEEN :from AND :to")
    long countFollowUps(@Param("branchId") Long branchId, @Param("open") Collection<EnquiryStatus> open,
                        @Param("from") LocalDate from, @Param("to") LocalDate to);

    boolean existsByTrialCode(String trialCode);

    /** The trial pass with this code (D76). Native: a public request has no tenant context. */
    @Query(value = "SELECT * FROM enquiries WHERE trial_code = :code", nativeQuery = true)
    java.util.Optional<Enquiry> findByTrialCodeNative(@Param("code") String code);

    /** Open enquiries (NEW, FOLLOW_UP, TRIAL) of the gym with this phone, any branch (D79). Native: no tenant context. */
    @Query(value = "SELECT * FROM enquiries WHERE gym_id = :gymId AND phone = :phone AND status IN ('NEW', 'FOLLOW_UP', 'TRIAL') ORDER BY id",
            nativeQuery = true)
    List<Enquiry> findOpenByPhone(@Param("gymId") Long gymId, @Param("phone") String phone);

    /** Trial passes that ended between {@code from} and {@code to}, still in TRIAL, all gyms (D76 reminder job). */
    @Query(value = "SELECT * FROM enquiries WHERE status = 'TRIAL' AND trial_end BETWEEN :from AND :to ORDER BY id", nativeQuery = true)
    List<Enquiry> findTrialsEndedBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
