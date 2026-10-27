package com.pulseport.fitplan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkoutCompletionRepository extends JpaRepository<WorkoutCompletion, Long> {

    Optional<WorkoutCompletion> findByMemberIdAndDoneDate(Long memberId, LocalDate doneDate);

    List<WorkoutCompletion> findByMemberIdAndDoneDateBetweenOrderByDoneDateDesc(Long memberId, LocalDate from, LocalDate to);
}
