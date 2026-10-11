package com.pulseport.gym;

import com.pulseport.audit.AuditService;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.security.GymStatusCache;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static com.pulseport.gym.GymStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GymStatusServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-10T06:00:00Z");

    /** Expected transition table from master plan M1.3a, written out independently of GymAction. */
    private static final Map<GymAction, Set<GymStatus>> ALLOWED = Map.ofEntries(
            Map.entry(GymAction.APPROVE, EnumSet.of(PENDING)),
            Map.entry(GymAction.REJECT, EnumSet.of(PENDING)),
            Map.entry(GymAction.HOLD, EnumSet.of(ACTIVE, GRACE)),
            Map.entry(GymAction.BLOCK, EnumSet.of(ACTIVE, GRACE, ON_HOLD)),
            Map.entry(GymAction.ACTIVATE, EnumSet.of(GRACE, ON_HOLD, BLOCKED)),
            Map.entry(GymAction.ACTIVATE_IN_GRACE, EnumSet.of(ON_HOLD, BLOCKED)),
            Map.entry(GymAction.RENEW, EnumSet.of(GRACE, ON_HOLD, BLOCKED)),
            Map.entry(GymAction.START_GRACE, EnumSet.of(ACTIVE)),
            Map.entry(GymAction.END_GRACE, EnumSet.of(GRACE)),
            Map.entry(GymAction.SCHEDULE_DELETION, EnumSet.of(BLOCKED)),
            Map.entry(GymAction.CANCEL_DELETION, EnumSet.of(DELETION_SCHEDULED)),
            Map.entry(GymAction.DELETE, EnumSet.of(DELETION_SCHEDULED)));

    private GymRepository gymRepository;
    private GymStatusCache gymStatusCache;
    private AuditService auditService;
    private GymStatusService service;

    @BeforeEach
    void setUp() {
        gymRepository = mock(GymRepository.class);
        gymStatusCache = mock(GymStatusCache.class);
        auditService = mock(AuditService.class);
        service = new GymStatusService(gymRepository, gymStatusCache, auditService, Clock.fixed(NOW, ZoneOffset.UTC),
                mock(com.pulseport.notification.NotificationService.class));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    static Stream<Arguments> everyActionFromEveryStatus() {
        return Arrays.stream(GymAction.values())
                .flatMap(action -> Arrays.stream(GymStatus.values()).map(status -> Arguments.of(action, status)));
    }

    @ParameterizedTest(name = "{0} from {1}")
    @MethodSource("everyActionFromEveryStatus")
    @DisplayName("transition table: allowed changes apply and audit; everything else is 422 INVALID_STATUS_TRANSITION")
    void transitionTable(GymAction action, GymStatus from) {
        Gym gym = gymIn(from);
        if (!action.systemOnly()) {
            TenantContext.set(1L, Role.PLATFORM_ADMIN, null, null);
        }

        if (ALLOWED.get(action).contains(from)) {
            Gym result = service.transition(gym.getId(), action, "reason");

            assertThat(result.getStatus()).isEqualTo(action.target());
            verify(gymRepository).save(gym);
            verify(auditService).record(eq(action.auditAction()), eq("GYM"), eq(10L), eq(10L),
                    argThat(d -> d.get("from").equals(from.name()) && d.get("to").equals(action.target().name())));
            verify(gymStatusCache).evict(10L);
        } else {
            assertThatThrownBy(() -> service.transition(gym.getId(), action, "reason"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION));
            assertThat(gym.getStatus()).isEqualTo(from);
            verify(gymRepository, never()).save(any());
            verifyNoInteractions(auditService);
        }
    }

    @Test
    @DisplayName("table in GymAction matches the specified table exactly")
    void actionTableMatchesSpecification() {
        for (GymAction action : GymAction.values()) {
            for (GymStatus status : GymStatus.values()) {
                assertThat(action.isAllowedFrom(status))
                        .as("%s from %s", action, status)
                        .isEqualTo(ALLOWED.get(action).contains(status));
            }
        }
    }

    @Test
    @DisplayName("reject, hold and block require a reason")
    void reasonRequired() {
        TenantContext.set(1L, Role.PLATFORM_ADMIN, null, null);
        for (GymAction action : EnumSet.of(GymAction.REJECT, GymAction.HOLD, GymAction.BLOCK)) {
            assertThatThrownBy(() -> service.transition(10L, action, "  "))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
        }
        verifyNoInteractions(gymRepository);
    }

    @Test
    @DisplayName("daily-job-only transitions are refused for an authenticated user")
    void systemOnlyActions() {
        TenantContext.set(1L, Role.PLATFORM_ADMIN, null, null);
        assertThatThrownBy(() -> service.transition(10L, GymAction.START_GRACE, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.transition(10L, GymAction.END_GRACE, null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("lifecycle timestamps and rejection reason are set")
    void lifecycleTimestamps() {
        TenantContext.set(1L, Role.PLATFORM_ADMIN, null, null);

        assertThat(transitionFrom(PENDING, GymAction.APPROVE, null).getApprovedAt()).isEqualTo(NOW);
        assertThat(transitionFrom(PENDING, GymAction.REJECT, " Incomplete documents ").getRejectionReason())
                .isEqualTo("Incomplete documents");
        assertThat(transitionFrom(ACTIVE, GymAction.BLOCK, "Unpaid").getBlockedAt()).isEqualTo(NOW);
        assertThat(transitionFrom(BLOCKED, GymAction.SCHEDULE_DELETION, null).getDeletionScheduledAt()).isEqualTo(NOW);
        assertThat(transitionFrom(DELETION_SCHEDULED, GymAction.CANCEL_DELETION, null).getDeletionScheduledAt()).isNull();
        assertThat(transitionFrom(DELETION_SCHEDULED, GymAction.DELETE, null).getDeletedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("unknown gym -> 404 NOT_FOUND")
    void unknownGym() {
        TenantContext.set(1L, Role.PLATFORM_ADMIN, null, null);
        when(gymRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transition(99L, GymAction.APPROVE, null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private Gym transitionFrom(GymStatus from, GymAction action, String reason) {
        Gym gym = gymIn(from);
        gym.setDeletionScheduledAt(NOW.minusSeconds(3600));
        return service.transition(gym.getId(), action, reason);
    }

    private Gym gymIn(GymStatus status) {
        Gym gym = Gym.builder().id(10L).name("Iron Temple").ownerName("Owner").email("o@example.com")
                .phone("9876543210").status(status).build();
        when(gymRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(gym));
        return gym;
    }
}
