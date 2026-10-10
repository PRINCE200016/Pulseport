package com.pulseport.jobs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DailyJobServiceIntegrationTest {

    @Autowired
    private DailyJobService dailyJobService;

    @Autowired
    private JobRunRepository jobRunRepository;

    @BeforeEach
    void setUp() {
        jobRunRepository.deleteAll();
    }

    @Test
    @DisplayName("Running daily job twice on the same day creates exactly one job_runs row")
    void runningDailyJobTwiceOnSameDayCreatesOneRow() {
        LocalDate testDate = LocalDate.of(2026, 10, 9);

        // First run
        DailyJobService.DailyJobResult firstResult = dailyJobService.runDailyJob(testDate);
        assertThat(firstResult).isNotNull();
        assertThat(firstResult.alreadyRan()).isFalse();
        assertThat(firstResult.status()).isEqualTo(JobRunStatus.SUCCESS);
        assertThat(jobRunRepository.count()).isEqualTo(1);

        // Second run on same day
        DailyJobService.DailyJobResult secondResult = dailyJobService.runDailyJob(testDate);
        assertThat(secondResult).isNotNull();
        assertThat(secondResult.alreadyRan()).isTrue();
        assertThat(secondResult.status()).isEqualTo(JobRunStatus.SUCCESS);

        // Verify still exactly one record exists in job_runs table
        assertThat(jobRunRepository.count()).isEqualTo(1);
    }
}
