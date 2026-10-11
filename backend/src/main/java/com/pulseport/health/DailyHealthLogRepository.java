package com.pulseport.health;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Always queried by member id: members see only their own rows (D4), staff after a scope check (D5). */
@Repository
public interface DailyHealthLogRepository extends JpaRepository<DailyHealthLog, Long> {

    Optional<DailyHealthLog> findByMemberIdAndLogDate(Long memberId, LocalDate logDate);

    List<DailyHealthLog> findByMemberIdAndLogDateBetweenOrderByLogDateAsc(Long memberId, LocalDate from, LocalDate to);
}
