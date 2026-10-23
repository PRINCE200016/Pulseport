package com.pulseport.gym;

import com.pulseport.audit.AuditLog;
import com.pulseport.audit.AuditLogRepository;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** D52: the owner sets a branch location; the welcome page and the member's profile carry it for directions. */
class BranchLocationIntegrationTest extends IntegrationTestSupport {

    private static final String LOCATION = "/api/v1/owner/branches/{id}/location";

    @Autowired private AuditLogRepository auditLogRepository;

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
        branchRepository.save(branch);
    }

    private ResultActions setLocation(String token, Long branchId, String json) throws Exception {
        return mockMvc.perform(put(LOCATION, branchId).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    @DisplayName("coordinates from the owner's phone are saved, audited, and shown on the welcome page and the member's profile")
    void coordinatesReachThePublicPageAndMembers() throws Exception {
        setLocation(owner, branch.getId(), "{\"latitude\": 18.5204303, \"longitude\": 73.8567437}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude").value(18.52043))
                .andExpect(jsonPath("$.data.longitude").value(73.856744))
                .andExpect(jsonPath("$.data.mapUrl").doesNotExist());

        Branch saved = branchRepository.findById(branch.getId()).orElseThrow();
        assertThat(saved.getLatitude()).isEqualByComparingTo(new BigDecimal("18.520430"));
        assertThat(auditLogRepository.findByTargetTypeAndTargetIdOrderByIdAsc("BRANCH", branch.getId()))
                .extracting(AuditLog::getAction).contains("BRANCH_LOCATION_UPDATED");

        mockMvc.perform(get("/api/v1/public/join/{t}", saved.getMemberQrToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page.branchAddress").value("12 MG Road, Pune"))
                .andExpect(jsonPath("$.data.page.branchLatitude").value(18.52043))
                .andExpect(jsonPath("$.data.page.branchLongitude").value(73.856744));

        String member = bearer(accessTokenFor(fx.gymA().branch1().members().get(0)));
        mockMvc.perform(get("/api/v1/me/profile").header("Authorization", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branchLocation.address").value("12 MG Road, Pune"))
                .andExpect(jsonPath("$.data.branchLocation.latitude").value(18.52043))
                .andExpect(jsonPath("$.data.branchLocation.longitude").value(73.856744));
    }

    @Test
    @DisplayName("a full Google Maps link gives its pin's coordinates; a short link is kept as a link; empty clears")
    void mapLinks() throws Exception {
        setLocation(owner, branch.getId(), """
                {"mapUrl": "https://www.google.com/maps/place/Iron+Temple/@18.52,73.85,17z/data=!3d18.5204303!4d73.8567437"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude").value(18.52043))
                .andExpect(jsonPath("$.data.mapUrl").value(org.hamcrest.Matchers.startsWith("https://www.google.com/maps/place/")));

        setLocation(owner, branch.getId(), "{\"mapUrl\": \"https://maps.app.goo.gl/Ab12Cd34Ef56Gh78\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude").doesNotExist())
                .andExpect(jsonPath("$.data.mapUrl").value("https://maps.app.goo.gl/Ab12Cd34Ef56Gh78"));
        mockMvc.perform(get("/api/v1/public/join/{t}", branch.getMemberQrToken()))
                .andExpect(jsonPath("$.data.page.branchMapUrl").value("https://maps.app.goo.gl/Ab12Cd34Ef56Gh78"))
                .andExpect(jsonPath("$.data.page.branchLatitude").doesNotExist());

        setLocation(owner, branch.getId(), "{\"latitude\": null, \"longitude\": null, \"mapUrl\": \"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latitude").doesNotExist())
                .andExpect(jsonPath("$.data.mapUrl").doesNotExist());
    }

    @Test
    @DisplayName("other sites, half coordinates and out-of-range values are field errors")
    void validation() throws Exception {
        setLocation(owner, branch.getId(), "{\"mapUrl\": \"https://evil.example/maps\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("mapUrl")));
        setLocation(owner, branch.getId(), "{\"latitude\": 18.5}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("coordinatesComplete")));
        setLocation(owner, branch.getId(), "{\"latitude\": 91, \"longitude\": 73.8}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("latitude")));
    }

    @Test
    @DisplayName("only the branch's own Gym Owner may set it: another gym's branch is 404, a Branch Admin is 403")
    void scopeAndRoles() throws Exception {
        String body = "{\"latitude\": 18.5, \"longitude\": 73.8}";
        setLocation(owner, fx.gymB().branch1().branch().getId(), body).andExpect(status().isNotFound());
        setLocation(bearer(accessTokenFor(fx.gymA().branch1().admin())), branch.getId(), body).andExpect(status().isForbidden());
        assertThat(branchRepository.findById(fx.gymB().branch1().branch().getId()).orElseThrow().getLatitude()).isNull();
    }
}
