package com.pulseport.audit;

import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import({AuditAspectIntegrationTest.AuditProbe.class, AuditAspectIntegrationTest.OuterProbe.class})
class AuditAspectIntegrationTest extends IntegrationTestSupport {

    @Autowired private AuditProbe probe;
    @Autowired private OuterProbe outer;
    @Autowired private AuditLogRepository auditLogRepository;

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("successful method writes one row with action, target, gym, details and the acting user")
    void writesAuditRow() {
        TenantContext.set(77L, Role.PLATFORM_ADMIN, null, null);
        long target = randomId();

        probe.succeed(target, 5L, "verified documents");

        List<AuditLog> rows = rowsFor(target);
        assertThat(rows).hasSize(1);
        AuditLog row = rows.get(0);
        assertThat(row.getAction()).isEqualTo("PROBE_SUCCEEDED");
        assertThat(row.getTargetType()).isEqualTo("PROBE");
        assertThat(row.getGymId()).isEqualTo(5L);
        assertThat(row.getActorUserId()).isEqualTo(77L);
        assertThat(row.getActorRole()).isEqualTo("PLATFORM_ADMIN");
        assertThat(row.getDetails()).containsEntry("reason", "verified documents");
        assertThat(row.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("method that throws writes nothing")
    void noRowWhenMethodFails() {
        long target = randomId();
        assertThatThrownBy(() -> probe.fail(target)).isInstanceOf(IllegalStateException.class);
        assertThat(rowsFor(target)).isEmpty();
    }

    @Test
    @DisplayName("audit row rolls back with the surrounding transaction")
    void rollsBackWithTransaction() {
        long target = randomId();
        assertThatThrownBy(() -> outer.succeedThenFail(target)).isInstanceOf(IllegalStateException.class);
        assertThat(rowsFor(target)).isEmpty();
    }

    @Test
    @DisplayName("without a tenant context the actor is SYSTEM")
    void systemActor() {
        long target = randomId();
        probe.succeed(target, null, "nightly job");

        AuditLog row = rowsFor(target).get(0);
        assertThat(row.getActorUserId()).isNull();
        assertThat(row.getActorRole()).isEqualTo(AuditLog.SYSTEM_ACTOR);
        assertThat(row.getGymId()).isNull();
    }

    private List<AuditLog> rowsFor(long target) {
        return auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("PROBE", target);
    }

    private static long randomId() {
        return ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    }

    @TestConfiguration
    static class AuditProbe {

        @Transactional
        @Audited(action = "PROBE_SUCCEEDED", targetType = "PROBE", targetId = "#result",
                gymId = "#gymId", details = "{reason: #reason}")
        public Long succeed(Long targetId, Long gymId, String reason) {
            return targetId;
        }

        @Transactional
        @Audited(action = "PROBE_FAILED", targetType = "PROBE", targetId = "#targetId")
        public Long fail(Long targetId) {
            throw new IllegalStateException("business rule violated");
        }
    }

    @TestConfiguration
    static class OuterProbe {

        private final AuditProbe probe;

        OuterProbe(AuditProbe probe) {
            this.probe = probe;
        }

        @Transactional
        public void succeedThenFail(Long targetId) {
            probe.succeed(targetId, 1L, "will be rolled back");
            throw new IllegalStateException("later step failed");
        }
    }
}
