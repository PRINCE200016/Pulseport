package com.pulseport.jobs;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface JobRunRepository extends JpaRepository<JobRun, Long> {

    boolean existsByJobNameAndRunDate(String jobName, LocalDate runDate);

    Optional<JobRun> findByJobNameAndRunDate(String jobName, LocalDate runDate);
}
