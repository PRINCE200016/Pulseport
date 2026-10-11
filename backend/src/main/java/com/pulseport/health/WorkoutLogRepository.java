package com.pulseport.health;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/** Always queried by member id (D4, D5). */
@Repository
public interface WorkoutLogRepository extends JpaRepository<WorkoutLog, Long> {

    long countByMemberId(Long memberId);

    List<WorkoutLog> findByMemberIdAndLogDateOrderByIdAsc(Long memberId, LocalDate logDate);

    List<WorkoutLog> findByMemberIdAndLogDateBetweenOrderByLogDateAscIdAsc(Long memberId, LocalDate from, LocalDate to);

    List<WorkoutLog> findByMemberIdAndLogDateBetweenOrderByLogDateDescIdDesc(Long memberId, LocalDate from, LocalDate to,
                                                                            Pageable pageable);
}
