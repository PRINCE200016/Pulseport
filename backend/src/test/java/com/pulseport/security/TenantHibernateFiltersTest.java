package com.pulseport.security;

import org.hibernate.Filter;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TenantHibernateFiltersTest {

    private Session session;
    private Filter filter;

    @BeforeEach
    void setUp() {
        session = mock(Session.class);
        filter = mock(Filter.class);
        when(session.enableFilter(anyString())).thenReturn(filter);
    }

    @Test
    @DisplayName("platform admin and no context: both filters disabled, none enabled")
    void noFilterForPlatformAdmin() {
        TenantHibernateFilters.apply(session, new TenantContext.TenantData(1L, Role.PLATFORM_ADMIN, null, null));
        TenantHibernateFilters.apply(session, null);

        verify(session, times(2)).disableFilter(TenantHibernateFilters.TENANT_FILTER);
        verify(session, times(2)).disableFilter(TenantHibernateFilters.BRANCH_FILTER);
        verify(session, never()).enableFilter(anyString());
    }

    @Test
    @DisplayName("gym owner and member: gym filter only (D4)")
    void gymFilterOnly() {
        TenantHibernateFilters.apply(session, new TenantContext.TenantData(2L, Role.GYM_OWNER, 5L, null));
        TenantHibernateFilters.apply(session, new TenantContext.TenantData(3L, Role.MEMBER, 5L, 8L));

        verify(session, times(2)).enableFilter(TenantHibernateFilters.TENANT_FILTER);
        verify(filter, times(2)).setParameter("gymId", 5L);
        verify(session, never()).enableFilter(TenantHibernateFilters.BRANCH_FILTER);
    }

    @Test
    @DisplayName("branch admin: gym and branch filters")
    void branchAdminGetsBothFilters() {
        TenantHibernateFilters.apply(session, new TenantContext.TenantData(4L, Role.BRANCH_ADMIN, 5L, 8L));

        verify(filter).setParameter("gymId", 5L);
        verify(filter).setParameter("branchId", 8L);
    }

    @Test
    @DisplayName("tenant role with missing gym claim matches no rows instead of seeing everything")
    void missingGymClaimFailsClosed() {
        TenantHibernateFilters.apply(session, new TenantContext.TenantData(6L, Role.GYM_OWNER, null, null));

        verify(filter).setParameter("gymId", -1L);
    }
}
