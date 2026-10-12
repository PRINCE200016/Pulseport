package com.pulseport.notification;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.auth.User;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M5.4: announcements per branch or gym-wide; role matrix, member visibility, notifications, tenant isolation. */
class AnnouncementIntegrationTest extends IntegrationTestSupport {

    private static final String MANAGE = "/api/v1/manage/announcements";

    @Autowired private AnnouncementRepository announcementRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private TenantFixture fx;

    @BeforeEach
    void setUp() {
        fx = createTenantFixture();
    }

    private ResultActions post_(User staff, String body) throws Exception {
        return mockMvc.perform(post(MANAGE).header("Authorization", bearer(accessTokenFor(staff)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long create(User staff, Long branchId) throws Exception {
        String body = branchId == null ? "{\"title\":\"Holiday\",\"message\":\"Closed on Monday\"}"
                : "{\"title\":\"Holiday\",\"message\":\"Closed on Monday\",\"branchId\":%d}".formatted(branchId);
        String json = post_(staff, body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.data.id")).longValue();
    }

    private ResultActions get_(User user, String url) throws Exception {
        return mockMvc.perform(get(url).header("Authorization", bearer(accessTokenFor(user))));
    }

    private ResultActions delete_(User user, long id) throws Exception {
        return mockMvc.perform(delete(MANAGE + "/{id}", id).header("Authorization", bearer(accessTokenFor(user))));
    }

    private long announcements(User member) {
        return notificationRepository.findByUserId(member.getId(), PageRequest.of(0, 50)).getContent().stream()
                .filter(n -> n.getType() == NotificationType.ANNOUNCEMENT).count();
    }

    @Test
    @DisplayName("owner posts gym-wide or to a branch, branch admin to own branch; members see and are notified accordingly")
    void createAndVisibility() throws Exception {
        long gymWide = create(fx.gymA().owner(), null);
        long branch2 = create(fx.gymA().owner(), fx.gymA().branch2().branch().getId());
        String body1 = post_(fx.gymA().branch1().admin(), "{\"title\":\"Yoga\",\"message\":\"New batch at 7\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchId").value(fx.gymA().branch1().branch().getId()))
                .andExpect(jsonPath("$.data.active").value(true))
                .andReturn().getResponse().getContentAsString();
        long branch1 = ((Number) JsonPath.read(body1, "$.data.id")).longValue();

        User member1 = fx.gymA().branch1().members().get(0);
        get_(member1, "/api/v1/me/announcements").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder((int) gymWide, (int) branch1)));
        get_(fx.gymA().branch2().members().get(0), "/api/v1/me/announcements")
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder((int) gymWide, (int) branch2)));
        get_(fx.gymB().branch1().members().get(0), "/api/v1/me/announcements").andExpect(jsonPath("$.data.totalItems").value(0));

        assertThat(announcements(member1)).isEqualTo(2);
        assertThat(announcements(fx.gymA().branch2().members().get(0))).isEqualTo(2);
        assertThat(announcements(fx.gymB().branch1().members().get(0))).isZero();
        assertThat(announcements(fx.gymA().branch1().admin())).isZero();

        get_(fx.gymA().branch1().admin(), MANAGE).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder((int) gymWide, (int) branch1)));
        get_(fx.gymA().owner(), MANAGE).andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder((int) gymWide, (int) branch1, (int) branch2)));
        get_(fx.gymA().owner(), MANAGE + "?branchId=" + fx.gymA().branch2().branch().getId())
                .andExpect(jsonPath("$.data.items[*].id", containsInAnyOrder((int) gymWide, (int) branch2)));
        get_(fx.gymB().owner(), MANAGE).andExpect(jsonPath("$.data.totalItems").value(0));

        assertThat(auditLogRepository.findAll().stream().filter(a -> "ANNOUNCEMENT_CREATED".equals(a.getAction())
                && Long.valueOf(gymWide).equals(a.getTargetId())).map(AuditLog::getGymId).toList())
                .containsExactly(fx.gymA().gym().getId());
    }

    @Test
    @DisplayName("validation and scope on create: other branch or gym is 404, members are forbidden, expiry at most 90 days")
    void createRules() throws Exception {
        post_(fx.gymA().branch1().admin(), "{\"title\":\"X\",\"message\":\"Y\",\"branchId\":%d}"
                .formatted(fx.gymA().branch2().branch().getId())).andExpect(status().isNotFound());
        post_(fx.gymB().owner(), "{\"title\":\"X\",\"message\":\"Y\",\"branchId\":%d}"
                .formatted(fx.gymA().branch1().branch().getId())).andExpect(status().isNotFound());
        post_(fx.gymA().branch1().members().get(0), "{\"title\":\"X\",\"message\":\"Y\"}").andExpect(status().isForbidden());
        post_(fx.gymA().owner(), "{\"title\":\"\",\"message\":\"Y\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        post_(fx.gymA().owner(), "{\"title\":\"X\",\"message\":\"Y\",\"expiresAt\":\"%s\"}"
                .formatted(Instant.now().minusSeconds(60))).andExpect(status().isBadRequest());
        post_(fx.gymA().owner(), "{\"title\":\"X\",\"message\":\"Y\",\"expiresAt\":\"%s\"}"
                .formatted(Instant.now().plus(Duration.ofDays(91)))).andExpect(status().isBadRequest());
        post_(fx.gymA().owner(), "{\"title\":\"X\",\"message\":\"Y\",\"expiresAt\":\"%s\"}"
                .formatted(Instant.now().plus(Duration.ofDays(60)))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branchId", nullValue()));
        get_(fx.gymA().branch1().members().get(0), MANAGE).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("delete: branch admin only own branch's (gym-wide is FORBIDDEN, others 404); owner any in the gym")
    void deleteRules() throws Exception {
        long gymWide = create(fx.gymA().owner(), null);
        long branch1 = create(fx.gymA().branch1().admin(), null);
        long branch2 = create(fx.gymA().branch2().admin(), null);
        User admin1 = fx.gymA().branch1().admin();

        delete_(admin1, gymWide).andExpect(status().isForbidden());
        delete_(admin1, branch2).andExpect(status().isNotFound());
        delete_(fx.gymB().owner(), branch1).andExpect(status().isNotFound());
        delete_(fx.gymB().branch1().admin(), branch1).andExpect(status().isNotFound());
        delete_(fx.gymA().branch1().members().get(0), branch1).andExpect(status().isForbidden());

        delete_(admin1, branch1).andExpect(status().isOk());
        delete_(fx.gymA().owner(), gymWide).andExpect(status().isOk());
        delete_(fx.gymA().owner(), gymWide).andExpect(status().isNotFound());
        assertThat(announcementRepository.findAllById(java.util.List.of(gymWide, branch1, branch2))).extracting(Announcement::getId)
                .containsExactly(branch2);
        assertThat(auditLogRepository.findAll().stream().filter(a -> "ANNOUNCEMENT_DELETED".equals(a.getAction())
                && Long.valueOf(branch1).equals(a.getTargetId())).toList()).hasSize(1);
    }

    @Test
    @DisplayName("expired announcements are hidden from members and flagged for staff")
    void expired() throws Exception {
        Instant now = Instant.now();
        Announcement old = announcementRepository.save(Announcement.builder().gymId(fx.gymA().gym().getId()).title("Old")
                .message("Gone").createdAt(now.minus(Duration.ofDays(10))).expiresAt(now.minus(Duration.ofDays(1))).build());
        get_(fx.gymA().branch1().members().get(0), "/api/v1/me/announcements")
                .andExpect(jsonPath("$.data.items[*].id", not(hasItem(old.getId().intValue()))));
        get_(fx.gymA().owner(), MANAGE).andExpect(jsonPath("$.data.items[0].id").value(old.getId()))
                .andExpect(jsonPath("$.data.items[0].active").value(false));
    }
}
