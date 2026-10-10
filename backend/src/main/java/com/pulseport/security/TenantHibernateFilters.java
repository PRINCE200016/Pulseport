package com.pulseport.security;

import org.hibernate.Session;

/**
 * The single definition of which Hibernate filters a caller gets (spec 5.3, D4). Used by both
 * {@link TenantFilterEnabler} (request EntityManager) and {@link TenantAwareJpaTransactionManager}
 * (every EntityManager a transaction creates, e.g. REQUIRES_NEW or async work).
 */
public final class TenantHibernateFilters {

    public static final String TENANT_FILTER = "tenantFilter";
    public static final String BRANCH_FILTER = "branchFilter";

    private TenantHibernateFilters() {}

    /**
     * Owner: own gym. Branch admin: own gym and branch. Member: own gym only (D4); services then
     * narrow to the member's own id. Platform admin or no tenant context: no filter.
     */
    public static void apply(Session session, TenantContext.TenantData tenant) {
        session.disableFilter(TENANT_FILTER);
        session.disableFilter(BRANCH_FILTER);

        if (tenant == null || tenant.role() == null || tenant.role() == Role.PLATFORM_ADMIN) {
            return;
        }

        // A tenant role without a gym claim must never see unfiltered data: -1 matches no row.
        session.enableFilter(TENANT_FILTER).setParameter("gymId", tenant.gymId() != null ? tenant.gymId() : -1L);

        if (tenant.role() == Role.BRANCH_ADMIN) {
            session.enableFilter(BRANCH_FILTER)
                    .setParameter("branchId", tenant.branchId() != null ? tenant.branchId() : -1L);
        }
    }
}
