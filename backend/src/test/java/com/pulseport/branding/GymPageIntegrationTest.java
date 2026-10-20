package com.pulseport.branding;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.datarights.GymPurgeService;
import com.pulseport.gym.Branch;
import com.pulseport.gym.GymStatus;
import com.pulseport.membership.AccessType;
import com.pulseport.membership.MembershipPlan;
import com.pulseport.membership.MembershipPlanRepository;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** W1: the gym welcome page editor, its photos and the public page a branch QR opens. */
class GymPageIntegrationTest extends IntegrationTestSupport {

    private static final String PAGE = "/api/v1/owner/gym-page";
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @MockBean private ImageStorage imageStorage;
    @Autowired private MembershipPlanRepository planRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ApplicationEventPublisher events;

    private TenantFixture fx;
    private String owner;
    private Branch branch;

    @BeforeEach
    void setUp() throws Exception {
        fx = createTenantFixture();
        owner = bearer(accessTokenFor(fx.gymA().owner()));
        branch = fx.gymA().branch1().branch();
        branch.setAddress("12 MG Road");
        branch.setCity("Pune");
        branch.setPhone("9876500001");
        branchRepository.save(branch);
        when(imageStorage.configured()).thenReturn(true);
        when(imageStorage.upload(anyString(), any(), anyString(), anyInt()))
                .thenAnswer(inv -> "https://res.cloudinary.com/demo/image/upload/v1/pulseport/" + inv.getArgument(0) + ".jpg");
    }

    private static String hours(String sundayCloses) {
        StringBuilder json = new StringBuilder("[");
        for (String day : List.of("MON", "TUE", "WED", "THU", "FRI", "SAT")) {
            json.append("{\"day\":\"").append(day).append("\",\"closed\":false,\"opens\":\"06:00\",\"closes\":\"22:00\"},");
        }
        json.append(sundayCloses == null ? "{\"day\":\"SUN\",\"closed\":true}" : "{\"day\":\"SUN\",\"closed\":false,\"opens\":\"08:00\",\"closes\":\"" + sundayCloses + "\"}");
        return json.append("]").toString();
    }

    private String pageJson(String extra) {
        return """
                {"tagline":"Train hard, stay kind","about":"Pune's friendliest gym since 2015.","welcomeMessage":"Welcome to the family!",
                 "facilities":["CARDIO","STEAM_SAUNA","CARDIO"],"openingHours":%s,"whatsapp":"9876543210","instagram":"@irontemple",
                 "website":"https://irontemple.in","offerTitle":"Diwali offer","offerDetails":"20%% off yearly plans",
                 "offerEndsOn":"%s"%s}
                """.formatted(hours(null), TODAY.plusDays(10), extra);
    }

    private String token() {
        return branch.getMemberQrToken();
    }

    @Test
    @DisplayName("the owner saves the page; the branch QR shows it with the branch details, plans and the running offer")
    void saveAndShow() throws Exception {
        planRepository.save(MembershipPlan.builder().gymId(branch.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500.00"))
                .description("Train any time").benefits(new ArrayList<>(List.of("Locker", "Steam and sauna"))).build());
        planRepository.save(MembershipPlan.builder().gymId(branch.getGymId()).accessType(AccessType.SINGLE_BRANCH)
                .branchId(fx.gymA().branch2().branch().getId()).name(unique("Other branch")).durationDays(30).price(BigDecimal.TEN).build());

        mockMvc.perform(put(PAGE).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON).content(pageJson("")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.facilities", hasSize(2)))
                .andExpect(jsonPath("$.data.instagram").value("irontemple"))
                .andExpect(jsonPath("$.data.openingHours", hasSize(7)));

        mockMvc.perform(get("/api/v1/public/join/{t}", token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.tagline").value("Train hard, stay kind"))
                .andExpect(jsonPath("$.data.page.branchAddress").value("12 MG Road, Pune"))
                .andExpect(jsonPath("$.data.page.branchPhone").value("9876500001"))
                .andExpect(jsonPath("$.data.page.offer.title").value("Diwali offer"))
                .andExpect(jsonPath("$.data.page.plans", hasSize(1)))
                .andExpect(jsonPath("$.data.page.plans[0].price").value(1500.0))
                .andExpect(jsonPath("$.data.page.plans[0].description").value("Train any time"))
                .andExpect(jsonPath("$.data.page.plans[0].benefits", hasSize(2)))
                .andExpect(jsonPath("$.data.page.openingHours[6].closed").value(true));
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "GYM_PAGE_UPDATED".equals(a.getAction())
                && branch.getGymId().equals(a.getGymId()));
    }

    @Test
    @DisplayName("hidden prices, an ended offer and a paused gym are never shown publicly")
    void publicRules() throws Exception {
        planRepository.save(MembershipPlan.builder().gymId(branch.getGymId()).accessType(AccessType.ALL_BRANCHES)
                .name(unique("Monthly")).durationDays(30).price(new BigDecimal("1500.00")).build());
        String ended = pageJson(",\"showPrices\":false").replace(TODAY.plusDays(10).toString(), TODAY.minusDays(1).toString());
        mockMvc.perform(put(PAGE).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON).content(ended))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/public/join/{t}", token()))
                .andExpect(jsonPath("$.data.page.offer").doesNotExist())
                .andExpect(jsonPath("$.data.page.plans[0].price").doesNotExist())
                .andExpect(jsonPath("$.data.page.plans[0].name").exists());

        var gym = fx.gymA().gym();
        gym.setStatus(GymStatus.ON_HOLD);
        gymRepository.save(gym);
        mockMvc.perform(get("/api/v1/public/join/{t}", token()))
                .andExpect(jsonPath("$.data.acceptingRegistrations").value(false))
                .andExpect(jsonPath("$.data.page").doesNotExist());
    }

    @Test
    @DisplayName("validation: unknown facility, partial or reversed hours, a non-https website and a bad phone are 400")
    void validation() throws Exception {
        for (String body : List.of(
                "{\"facilities\":[\"SWIMMING_POOL\"]}",
                "{\"openingHours\":[{\"day\":\"MON\",\"closed\":false,\"opens\":\"06:00\",\"closes\":\"22:00\"}]}",
                "{\"openingHours\":" + hours("07:00") + "}",
                "{\"website\":\"http://irontemple.in\"}",
                "{\"website\":\"javascript:alert(1)\"}",
                "{\"whatsapp\":\"12345\"}")) {
            mockMvc.perform(put(PAGE).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        }
    }

    private MockMultipartFile png() {
        return new MockMultipartFile("file", "photo", "image/png", PNG);
    }

    private long addPhoto(String caption) throws Exception {
        String body = mockMvc.perform(multipart(PAGE + "/photos").file(png()).param("caption", caption).header("Authorization", owner))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$.data.photos[*].id");
        return ids.get(ids.size() - 1).longValue();
    }

    @Test
    @DisplayName("photos: six slots at most, captions, reordering and removal (image deleted from storage)")
    void photos() throws Exception {
        long first = addPhoto("Cardio floor");
        long second = addPhoto("Steam room");
        verify(imageStorage).upload(eq("gyms/" + branch.getGymId() + "/photos/1"), eq(PNG), eq("image/png"), eq(1600));
        for (int i = 3; i <= 6; i++) {
            addPhoto("Photo " + i);
        }
        mockMvc.perform(multipart(PAGE + "/photos").file(png()).header("Authorization", owner))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("file"));

        mockMvc.perform(patch(PAGE + "/photos/{id}", first).header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"caption\":\"Our cardio zone\"}"))
                .andExpect(jsonPath("$.data.photos[0].caption").value("Our cardio zone"));

        String order = mockMvc.perform(get(PAGE).header("Authorization", owner)).andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(order, "$.data.photos[*].id");
        List<Long> reversed = ids.stream().map(Number::longValue).sorted((a, b) -> Long.compare(b, a)).toList();
        mockMvc.perform(put(PAGE + "/photos/order").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"photoIds\":" + reversed + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.photos[0].id").value(reversed.get(0)));
        mockMvc.perform(put(PAGE + "/photos/order").header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"photoIds\":[" + first + "]}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete(PAGE + "/photos/{id}", second).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.photos", hasSize(5)));
        verify(imageStorage).delete("gyms/" + branch.getGymId() + "/photos/2");
        mockMvc.perform(get("/api/v1/public/join/{t}", token())).andExpect(jsonPath("$.data.page.photos", hasSize(5)));

        // the freed slot is reused
        addPhoto("New");
        verify(imageStorage, times(2)).upload(eq("gyms/" + branch.getGymId() + "/photos/2"), any(), anyString(), anyInt());
    }

    @Test
    @DisplayName("tenant isolation and roles: another gym's photo is 404; staff and members cannot edit; storage failure is 503")
    void scopeAndRoles() throws Exception {
        long photo = addPhoto("Ours");
        String otherOwner = bearer(accessTokenFor(fx.gymB().owner()));
        mockMvc.perform(delete(PAGE + "/photos/{id}", photo).header("Authorization", otherOwner)).andExpect(status().isNotFound());
        mockMvc.perform(patch(PAGE + "/photos/{id}", photo).header("Authorization", otherOwner)
                .contentType(MediaType.APPLICATION_JSON).content("{\"caption\":\"x\"}")).andExpect(status().isNotFound());
        mockMvc.perform(get(PAGE).header("Authorization", otherOwner)).andExpect(jsonPath("$.data.photos", hasSize(0)));

        for (var user : List.of(fx.gymA().branch1().admin(), fx.gymA().branch1().members().get(0))) {
            String token = bearer(accessTokenFor(user));
            mockMvc.perform(get(PAGE).header("Authorization", token)).andExpect(status().isForbidden());
            mockMvc.perform(put(PAGE).header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get(PAGE)).andExpect(status().isUnauthorized());

        when(imageStorage.upload(anyString(), any(), anyString(), anyInt()))
                .thenThrow(new ImageStorage.ImageStorageException("down"));
        mockMvc.perform(multipart(PAGE + "/photos").file(png()).header("Authorization", owner))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.errorCode").value("STORAGE_UNAVAILABLE"));
    }

    @Test
    @DisplayName("a purged gym's six photo slots are deleted from storage; an unsaved page is empty, not an error")
    void purgeAndEmpty() throws Exception {
        mockMvc.perform(get(PAGE).header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tagline").value(nullValue()))
                .andExpect(jsonPath("$.data.maxPhotos").value(6));
        mockMvc.perform(get("/api/v1/public/join/{t}", token())).andExpect(jsonPath("$.data.page.facilities", hasSize(0)));

        events.publishEvent(new GymPurgeService.GymPurged(fx.gymB().gym().getId()));
        for (int slot = 1; slot <= 6; slot++) {
            verify(imageStorage).delete("gyms/" + fx.gymB().gym().getId() + "/photos/" + slot);
        }
        verify(imageStorage, never()).delete("gyms/" + fx.gymA().gym().getId() + "/photos/1");
    }
}
