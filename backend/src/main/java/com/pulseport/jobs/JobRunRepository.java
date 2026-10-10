package com.pulseport.jobs;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface JobRunRepository extends JpaRepository<JobRun, Long> {

    boolean existsByJobNameAndRunDate(String jobName, LocalDate runDate);

    Optional<JobRun> findByJobNameAndRunDate(String jobName, LocalDate runDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM JobRun r WHERE r.jobName = :jobName AND r.runDate = :runDate")
    Optional<JobRun> findForUpdate(@Param("jobName") String jobName, @Param("runDate") LocalDate runDate);
}
