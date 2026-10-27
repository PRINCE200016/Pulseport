package com.pulseport.enquiry;

import com.pulseport.gym.Branch;
import com.pulseport.notification.NotificationRepository;
import com.pulseport.notification.NotificationType;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.RateLimitFilter;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Round 2 #18 (D79): enquiries from the public gym page. */
class OnlineEnquiryIntegrationTest extends IntegrationTestSupport {

    @Autowired private EnquiryRepository enquiryRepository;
    @Autowired private EnquiryNoteRepository noteRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private RateLimitFilter rateLimitFilter;

    private TenantFixture fx;
    private Branch branch1;

    @BeforeEach
    void setUp() {
        rateLimitFilter.reset();
        fx = createTenantFixture();
        subscribeGym(fx.gymA().gym(), PlanFeature.ENQUIRIES);
        subscribeGym(fx.gymB().gym());
        branch1 = fx.gymA().branch1().branch();
    }

    private static String ip() {
        return "198.51.%d.%d".formatted(UUID.randomUUID().hashCode() & 0xFF, UUID.randomUUID().hashCode() & 0xFF);
    }

    private ResultActions send(Branch branch, String ip, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/public/join/{token}/enquiry", branch.getMemberQrToken()).header("X-Forwarded-For", ip)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private List<Enquiry> enquiriesOf(String phone) {
        return enquiryRepository.findAll().stream().filter(e -> e.getPhone().equals(phone)).toList();
    }

    @Test
    @DisplayName("creates a WEBSITE enquiry at the page's branch with a normalised phone and tells the staff; a repeat adds a note")
    void createsAndDedupes() throws Exception {
        mockMvc.perform(get("/api/v1/public/join/{token}", branch1.getMemberQrToken()))
                .andExpect(jsonPath("$.data.acceptingEnquiries").value(true));
        String phone = "9" + String.format("%09d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L));
        String body = "{\"name\": \"Meera Iyer\", \"phone\": \"+91 %s %s\", \"interest\": \"Yoga\", \"website\": \"\"}"
                .formatted(phone.substring(0, 5), phone.substring(5));
        send(branch1, ip(), body).andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Thank you! The gym will contact you soon."));

        List<Enquiry> created = enquiriesOf(phone);
        assertThat(created).hasSize(1).first().satisfies(e -> {
            assertThat(e.getSource()).isEqualTo(EnquirySource.WEBSITE);
            assertThat(e.getBranchId()).isEqualTo(branch1.getId());
            assertThat(e.getStatus()).isEqualTo(EnquiryStatus.NEW);
            assertThat(e.getNextFollowUp()).isNotNull();
        });
        Long adminId = fx.gymA().branch1().admin().getId();
        assertThat(notificationRepository.findAll()).anyMatch(n -> n.getUserId().equals(adminId)
                && n.getType() == NotificationType.ENQUIRY_ONLINE && n.getTitle().contains("Meera Iyer"));

        send(fx.gymA().branch2().branch(), ip(), body.replace("Yoga", "Zumba")).andExpect(status().isOk());
        assertThat(enquiriesOf(phone)).hasSize(1);
        assertThat(noteRepository.findAll()).anyMatch(n -> n.getEnquiryId().equals(created.get(0).getId())
                && n.getNote().equals("Asked again online: Zumba"));
    }

    @Test
    @DisplayName("honeypot: success answer, nothing saved; invalid phone 400; gym without ENQUIRIES 404; 5 per hour per IP")
    void guards() throws Exception {
        String phone = "8" + String.format("%09d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 1_000_000_000L));
        send(branch1, ip(), "{\"name\": \"Bot\", \"phone\": \"%s\", \"website\": \"http://spam\"}".formatted(phone))
                .andExpect(status().isOk());
        assertThat(enquiriesOf(phone)).isEmpty();
        send(branch1, ip(), "{\"name\": \"Asha\", \"phone\": \"12345\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));

        Branch gymB = fx.gymB().branch1().branch();
        mockMvc.perform(get("/api/v1/public/join/{token}", gymB.getMemberQrToken()))
                .andExpect(jsonPath("$.data.acceptingEnquiries").value(false));
        send(gymB, ip(), "{\"name\": \"Asha\", \"phone\": \"%s\"}".formatted(phone)).andExpect(status().isNotFound());

        String sameIp = ip();
        for (int i = 0; i < 5; i++) {
            send(branch1, sameIp, "{\"name\": \"Bot\", \"phone\": \"%s\", \"website\": \"x\"}".formatted(phone)).andExpect(status().isOk());
        }
        send(branch1, sameIp, "{\"name\": \"Bot\", \"phone\": \"%s\"}".formatted(phone)).andExpect(status().isTooManyRequests());
    }
}
