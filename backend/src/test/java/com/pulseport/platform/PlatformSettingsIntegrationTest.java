package com.pulseport.platform;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymStatus;
import com.pulseport.security.Role;
import com.pulseport.support.IntegrationTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Comparator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PlatformSettingsIntegrationTest extends IntegrationTestSupport {

    private static final String SETTINGS = "/api/v1/platform/settings";
    private static final String QR = SETTINGS + "/registration-qr";

    @Autowired private AuditLogRepository auditLogRepository;

    private String adminToken;

    @BeforeEach
    void admin() throws Exception {
        adminToken = bearer(accessTokenFor(createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null)));
    }

    /** Settings are shared by every test in the context: restore the defaults (D15). */
    @AfterEach
    void restoreDefaults() {
        PlatformSettings settings = platformSettingsRepository.current();
        settings.setGracePeriodDays(7);
        settings.setDeletionRetentionDays(90);
        settings.setChatRetentionDays(30);
        platformSettingsRepository.save(settings);
    }

    @Test
    @DisplayName("GET returns the D15 defaults and the registration URL built from PUBLIC_BASE_URL")
    void getSettings() throws Exception {
        mockMvc.perform(get(SETTINGS).header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.gracePeriodDays").value(7))
                .andExpect(jsonPath("$.data.deletionRetentionDays").value(90))
                .andExpect(jsonPath("$.data.chatRetentionDays").value(30))
                .andExpect(jsonPath("$.data.registrationUrl").value("http://localhost:5173/register-gym/" + registrationToken()));
    }

    @Test
    @DisplayName("PUT updates the settings and writes SETTINGS_UPDATED audit")
    void update() throws Exception {
        long auditBefore = auditCount();
        mockMvc.perform(put(SETTINGS).header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gracePeriodDays\": 10, \"deletionRetentionDays\": 120, \"chatRetentionDays\": 14}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.gracePeriodDays").value(10))
                .andExpect(jsonPath("$.data.deletionRetentionDays").value(120))
                .andExpect(jsonPath("$.data.chatRetentionDays").value(14));

        assertThat(platformSettingsRepository.current().getGracePeriodDays()).isEqualTo(10);
        assertThat(auditCount()).isEqualTo(auditBefore + 1);
        AuditLog row = auditLogRepository.findAll().stream()
                .filter(a -> a.getAction().equals("SETTINGS_UPDATED"))
                .max(Comparator.comparing(AuditLog::getId)).orElseThrow();
        assertThat(row.getDetails()).containsEntry("gracePeriodDays", 10).containsEntry("chatRetentionDays", 14);
    }

    @Test
    @DisplayName("out-of-range or missing values -> 400 with field errors; nothing changes")
    void rangeValidation() throws Exception {
        mockMvc.perform(put(SETTINGS).header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gracePeriodDays\": 31, \"deletionRetentionDays\": 29, \"chatRetentionDays\": 31}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field").value(org.hamcrest.Matchers.containsInAnyOrder(
                        "gracePeriodDays", "deletionRetentionDays", "chatRetentionDays")));
        mockMvc.perform(put(SETTINGS).header("Authorization", adminToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gracePeriodDays\": -1}"))
                .andExpect(status().isBadRequest());

        assertThat(platformSettingsRepository.current().getGracePeriodDays()).isEqualTo(7);
    }

    @Test
    @DisplayName("format=png returns a PNG whose QR decodes to the registration URL")
    void qrPng() throws Exception {
        byte[] png = mockMvc.perform(get(QR).param("format", "png").header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("pulseport-gym-registration-qr.png")))
                .andReturn().getResponse().getContentAsByteArray();

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image.getWidth()).isEqualTo(512);
        String decoded = new MultiFormatReader().decode(
                new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)))).getText();
        assertThat(decoded).isEqualTo("http://localhost:5173/register-gym/" + registrationToken());
    }

    @Test
    @DisplayName("format=pdf returns a one-page poster containing the title and the registration URL")
    void qrPdf() throws Exception {
        byte[] pdf = mockMvc.perform(get(QR).param("format", "pdf").header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        PdfReader reader = new PdfReader(pdf);
        try {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains("Register your gym").contains(registrationToken());
        } finally {
            reader.close();
        }
    }

    @Test
    @DisplayName("default format is PNG; unknown format -> 400 VALIDATION_ERROR JSON")
    void qrFormat() throws Exception {
        mockMvc.perform(get(QR).header("Authorization", adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));
        mockMvc.perform(get(QR).param("format", "svg").header("Authorization", adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("format"));
    }

    @Test
    @DisplayName("a Gym Owner gets 403 on every settings endpoint; anonymous gets 401")
    void roles() throws Exception {
        Gym gym = createGym(GymStatus.ACTIVE);
        String ownerToken = bearer(accessTokenFor(createUser(Role.GYM_OWNER, gym.getId(), null, "ACTIVE", null)));

        mockMvc.perform(get(SETTINGS).header("Authorization", ownerToken)).andExpect(status().isForbidden());
        mockMvc.perform(put(SETTINGS).header("Authorization", ownerToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gracePeriodDays\": 1, \"deletionRetentionDays\": 30, \"chatRetentionDays\": 1}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(QR).header("Authorization", ownerToken)).andExpect(status().isForbidden());
        mockMvc.perform(get(QR)).andExpect(status().isUnauthorized());
    }

    private long auditCount() {
        return auditLogRepository.findAll().stream().filter(a -> a.getAction().equals("SETTINGS_UPDATED")).count();
    }
}
