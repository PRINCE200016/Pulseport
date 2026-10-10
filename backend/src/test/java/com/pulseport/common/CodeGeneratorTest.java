package com.pulseport.common;

import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against PostgreSQL: codes depend on a sequence and on UPDATE ... RETURNING. */
class CodeGeneratorTest extends IntegrationTestSupport {

    @Autowired
    private CodeGenerator codeGenerator;

    @Test
    @DisplayName("formats: GYM0007, GYM0007-B01, GYM0007-B12, GYM0007-M0123")
    void formats() {
        assertThat(CodeGenerator.formatGymCode(7)).isEqualTo("GYM0007");
        assertThat(CodeGenerator.formatBranchCode("GYM0007", 1)).isEqualTo("GYM0007-B01");
        assertThat(CodeGenerator.formatBranchCode("GYM0007", 12)).isEqualTo("GYM0007-B12");
        assertThat(CodeGenerator.formatMemberCode("GYM0007", 123)).isEqualTo("GYM0007-M0123");
    }

    @Test
    @DisplayName("branch and member numbers are per gym and start at 1")
    void perGymCounters() {
        Gym gymA = createGym(GymStatus.ACTIVE);
        Gym gymB = createGym(GymStatus.ACTIVE);

        assertThat(codeGenerator.nextBranchCode(gymA.getId(), "GYM0001")).isEqualTo("GYM0001-B01");
        assertThat(codeGenerator.nextBranchCode(gymA.getId(), "GYM0001")).isEqualTo("GYM0001-B02");
        assertThat(codeGenerator.nextBranchCode(gymB.getId(), "GYM0002")).isEqualTo("GYM0002-B01");
        assertThat(codeGenerator.nextMemberCode(gymA.getId(), "GYM0001")).isEqualTo("GYM0001-M0001");
    }

    @Test
    @DisplayName("concurrent calls never produce duplicate gym, branch or member codes")
    void uniqueUnderConcurrency() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);

        List<String> gymCodes = runConcurrently(20, () -> codeGenerator.nextGymCode());
        List<String> branchCodes = runConcurrently(20, () -> codeGenerator.nextBranchCode(gym.getId(), "GYM9999"));
        List<String> memberCodes = runConcurrently(20, () -> codeGenerator.nextMemberCode(gym.getId(), "GYM9999"));

        assertThat(gymCodes).doesNotHaveDuplicates().allMatch(c -> c.matches("GYM\\d{4,}"));
        assertThat(branchCodes).doesNotHaveDuplicates()
                .containsExactlyInAnyOrderElementsOf(IntStream.rangeClosed(1, 20)
                        .mapToObj(i -> CodeGenerator.formatBranchCode("GYM9999", i)).toList());
        assertThat(memberCodes).doesNotHaveDuplicates().hasSize(20);
    }

    private static List<String> runConcurrently(int count, Callable<String> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<String>> futures = pool.invokeAll(IntStream.range(0, count).mapToObj(i -> task).toList());
            List<String> results = new java.util.ArrayList<>();
            for (Future<String> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
