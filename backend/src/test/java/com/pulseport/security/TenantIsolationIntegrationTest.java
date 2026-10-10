package com.pulseport.security;

import com.jayway.jsonpath.JsonPath;
import com.pulseport.auth.User;
import com.pulseport.support.IntegrationTestSupport;
import com.pulseport.support.TenantFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;

import static com.pulseport.support.TenantFixture.ids;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tenant isolation (master plan 10.2) across every way a query can reach Hibernate: the request
 * EntityManager, a REQUIRES_NEW transaction (new EntityManager) and an async executor thread.
 */
class TenantIsolationIntegrationTest extends IntegrationTestSupport {

    private static final String SAME_TX = "/api/v1/test/tenant-probe/users";
    private static final String REQUIRES_NEW = "/api/v1/test/tenant-probe/users-requires-new";
    private static final String ASYNC = "/api/v1/test/tenant-probe/users-async";
    private static final String BY_ID = "/api/v1/test/tenant-probe/users/{id}";

    private TenantFixture fx;

    @BeforeEach
    void fixture() {
        fx = createTenantFixture();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {SAME_TX, REQUIRES_NEW, ASYNC})
    @DisplayName("gym owner sees exactly the users of their own gym")
    void ownerScopedToGym(String probe) throws Exception {
        assertThat(visibleIds(probe, fx.gymA().owner()))
                .containsExactlyInAnyOrderElementsOf(ids(fx.gymA().allUsers()));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {SAME_TX, REQUIRES_NEW, ASYNC})
    @DisplayName("branch admin sees exactly the users of their own branch")
    void branchAdminScopedToBranch(String probe) throws Exception {
        assertThat(visibleIds(probe, fx.gymA().branch1().admin()))
                .containsExactlyInAnyOrderElementsOf(ids(fx.gymA().branch1().allUsers()));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {SAME_TX, REQUIRES_NEW, ASYNC})
    @DisplayName("member gets the gym filter only (D4), never another gym's rows")
    void memberScopedToGym(String probe) throws Exception {
        assertThat(visibleIds(probe, fx.gymB().branch2().members().get(0)))
                .containsExactlyInAnyOrderElementsOf(ids(fx.gymB().allUsers()));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {SAME_TX, REQUIRES_NEW, ASYNC})
    @DisplayName("platform admin is not tenant-filtered")
    void platformAdminSeesAll(String probe) throws Exception {
        User platformAdmin = createUser(Role.PLATFORM_ADMIN, null, null, "ACTIVE", null);
        assertThat(visibleIds(probe, platformAdmin))
                .containsAll(ids(fx.gymA().allUsers()))
                .containsAll(ids(fx.gymB().allUsers()));
    }

    @Test
    @DisplayName("find-by-id outside the caller's scope returns 404 NOT_FOUND, never 403")
    void findByIdOutOfScopeIs404() throws Exception {
        String ownerA = bearer(accessTokenFor(fx.gymA().owner()));
        String adminA1 = bearer(accessTokenFor(fx.gymA().branch1().admin()));
        Long memberA1 = fx.gymA().branch1().members().get(0).getId();
        Long memberA2 = fx.gymA().branch2().members().get(0).getId();
        Long memberB1 = fx.gymB().branch1().members().get(0).getId();

        // Owner of gym A -> gym B resource
        mockMvc.perform(get(BY_ID, memberB1).header("Authorization", ownerA))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        // Branch admin of A1 -> member of A2 (same gym)
        mockMvc.perform(get(BY_ID, memberA2).header("Authorization", adminA1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
        // Non-existent id is indistinguishable from out-of-scope
        mockMvc.perform(get(BY_ID, Long.MAX_VALUE).header("Authorization", ownerA))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));

        // In scope
        mockMvc.perform(get(BY_ID, memberA2).header("Authorization", ownerA)).andExpect(status().isOk());
        mockMvc.perform(get(BY_ID, memberA1).header("Authorization", adminA1)).andExpect(status().isOk());
    }

    private List<Long> visibleIds(String probe, User caller) throws Exception {
        String body = mockMvc.perform(get(probe).header("Authorization", bearer(accessTokenFor(caller))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Number> raw = JsonPath.read(body, "$");
        return raw.stream().map(Number::longValue).toList();
    }
}
