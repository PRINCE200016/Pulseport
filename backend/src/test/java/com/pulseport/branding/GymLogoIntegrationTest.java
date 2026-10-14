package com.pulseport.branding;

import com.pulseport.audit.AuditLogRepository;
import com.pulseport.datarights.GymPurgeService;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M6.3: logo upload and removal by the Gym Owner, validation, storage failures, /auth/me branding, roles, audit. */
class GymLogoIntegrationTest extends IntegrationTestSupport {

    private static final String LOGO = "/api/v1/owner/gym/logo";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    @MockBean private ImageStorage imageStorage;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ApplicationEventPublisher events;

    private TenantFixture fx;
    private String owner;
    private String url;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        url = "https://res.cloudinary.com/demo/image/upload/v1/pulseport/gyms/" + fx.gymA().gym().getId() + "/logo.png";
        when(imageStorage.configured()).thenReturn(true);
        when(imageStorage.upload(anyString(), any(), anyString())).thenReturn(url);
    }

    private MockMultipartHttpServletRequestBuilder upload(byte[] content, String declaredType, String token) {
        MockMultipartHttpServletRequestBuilder request = multipart(LOGO).file(new MockMultipartFile("file", "logo", declaredType, content));
        request.with(r -> {
            r.setMethod("PUT");
            return r;
        });
        request.header("Authorization", token);
        return request;
    }

    @Test
    @DisplayName("the owner uploads a PNG; every user of the gym gets the logo and gym name from /auth/me; other gyms do not")
    void uploadAndBranding() throws Exception {
        mockMvc.perform(upload(PNG, "application/octet-stream", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.logoUrl").value(url));
        verify(imageStorage).upload(eq("gyms/" + fx.gymA().gym().getId() + "/logo"), eq(PNG), eq("image/png"));

        mockMvc.perform(get("/api/v1/owner/gym").header("Authorization", owner)).andExpect(jsonPath("$.data.logoUrl").value(url));
        for (var user : fx.gymA().allUsers()) {
            mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(accessTokenFor(user))))
                    .andExpect(jsonPath("$.data.gymLogoUrl").value(url))
                    .andExpect(jsonPath("$.data.gymName").value(fx.gymA().gym().getName()));
        }
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(accessTokenFor(fx.gymB().branch1().members().get(0)))))
                .andExpect(jsonPath("$.data.gymLogoUrl").doesNotExist())
                .andExpect(jsonPath("$.data.gymName").value(fx.gymB().gym().getName()));
        String admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", admin)).andExpect(jsonPath("$.data.gymLogoUrl").doesNotExist());
        mockMvc.perform(get("/api/v1/platform/gyms/{id}", fx.gymA().gym().getId()).header("Authorization", admin))
                .andExpect(jsonPath("$.data.logoUrl").value(url));

        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_LOGO_UPDATED".equals(a.getAction())
                && fx.gymA().gym().getId().equals(a.getGymId()));
    }

    @Test
    @DisplayName("JPEG and WebP are accepted by content; SVG, text, empty and over-1 MB files are 400 without reaching storage")
    void validation() throws Exception {
        mockMvc.perform(upload(JPEG, "image/png", owner)).andExpect(status().isOk());
        verify(imageStorage).upload(anyString(), eq(JPEG), eq("image/jpeg"));
        mockMvc.perform(upload(WEBP, "image/webp", owner)).andExpect(status().isOk());
        verify(imageStorage).upload(anyString(), eq(WEBP), eq("image/webp"));

        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>".getBytes();
        byte[] tooBig = Arrays.copyOf(PNG, GymLogoService.MAX_BYTES + 1);
        for (byte[] bad : new byte[][] {svg, "hello".getBytes(), new byte[0], tooBig}) {
            mockMvc.perform(upload(bad, "image/png", owner))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("file"));
        }
        mockMvc.perform(multipart(LOGO).with(r -> { r.setMethod("PUT"); return r; }).header("Authorization", owner))
                .andExpect(status().isBadRequest());
        verify(imageStorage, never()).upload(anyString(), eq(svg), anyString());
    }

    @Test
    @DisplayName("storage not configured or failing: 503 STORAGE_UNAVAILABLE and the old logo stays")
    void storageFailure() throws Exception {
        mockMvc.perform(upload(PNG, "image/png", owner)).andExpect(status().isOk());
        when(imageStorage.upload(anyString(), any(), anyString()))
                .thenThrow(new ImageStorage.ImageStorageException("Image storage is not configured"));

        mockMvc.perform(upload(PNG, "image/png", owner))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("STORAGE_UNAVAILABLE"));
        assertThat(gymRepository.findById(fx.gymA().gym().getId()).orElseThrow().getLogoUrl()).isEqualTo(url);
    }

    @Test
    @DisplayName("removal clears the URL and deletes the image; a purged gym's logo is deleted too")
    void removeAndPurge() throws Exception {
        mockMvc.perform(upload(PNG, "image/png", owner)).andExpect(status().isOk());
        mockMvc.perform(delete(LOGO).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.logoUrl").doesNotExist());
        verify(imageStorage).delete("gyms/" + fx.gymA().gym().getId() + "/logo");
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", owner)).andExpect(jsonPath("$.data.gymLogoUrl").doesNotExist());
        mockMvc.perform(delete(LOGO).header("Authorization", owner)).andExpect(status().isOk());
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_LOGO_REMOVED".equals(a.getAction())
                && fx.gymA().gym().getId().equals(a.getGymId()));

        events.publishEvent(new GymPurgeService.GymPurged(fx.gymB().gym().getId()));
        verify(imageStorage).delete("gyms/" + fx.gymB().gym().getId() + "/logo");
    }

    @Test
    @DisplayName("role matrix: only the Gym Owner may change the logo; anonymous is 401")
    void roleMatrix() throws Exception {
        for (var user : java.util.List.of(fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0))) {
            String token = bearer(accessTokenFor(user));
            mockMvc.perform(upload(PNG, "image/png", token)).andExpect(status().isForbidden());
            mockMvc.perform(delete(LOGO).header("Authorization", token)).andExpect(status().isForbidden());
        }
        String admin = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
        mockMvc.perform(upload(PNG, "image/png", admin)).andExpect(status().isForbidden());
        mockMvc.perform(delete(LOGO)).andExpect(status().isUnauthorized());
        verify(imageStorage, never()).upload(anyString(), any(), anyString());
    }
}
