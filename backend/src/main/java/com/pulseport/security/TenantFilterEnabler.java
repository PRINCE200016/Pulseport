package com.pulseport.security;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Session;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Enables the Hibernate tenant filters for the current request according to {@link TenantContext}.
 *
 * <p>Filters live on a Hibernate Session, and with open-in-view disabled every repository call
 * would otherwise get a fresh session without them. For tenant-scoped roles this filter therefore
 * opens one EntityManager per request, enables the filters on it and binds it to the thread
 * (the same mechanism as Spring's OpenEntityManagerInViewFilter). Every transaction in the request
 * joins that EntityManager, so queries are tenant-scoped without any hand-written conditions.
 * The JDBC connection is still acquired lazily per transaction, so idle requests hold no connection.</p>
 *
 * <p>Note: {@code findById}/{@code EntityManager.find} bypass Hibernate filters by design;
 * services must check those results with {@link TenantGuard}.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantFilterEnabler extends OncePerRequestFilter {

    public static final String TENANT_FILTER = "tenantFilter";
    public static final String BRANCH_FILTER = "branchFilter";

    private final EntityManagerFactory entityManagerFactory;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        Role role = TenantContext.getRole();
        if (role == null || role == Role.PLATFORM_ADMIN) {
            // Unauthenticated or platform-wide access: no tenant filter, nothing to bind.
            filterChain.doFilter(request, response);
            return;
        }

        if (TransactionSynchronizationManager.hasResource(entityManagerFactory)) {
            EntityManagerHolder holder =
                    (EntityManagerHolder) TransactionSynchronizationManager.getResource(entityManagerFactory);
            enableFiltersForRole(holder.getEntityManager().unwrap(Session.class),
                    role, TenantContext.getGymId(), TenantContext.getBranchId());
            filterChain.doFilter(request, response);
            return;
        }

        EntityManager entityManager = entityManagerFactory.createEntityManager();
        try {
            enableFiltersForRole(entityManager.unwrap(Session.class),
                    role, TenantContext.getGymId(), TenantContext.getBranchId());
            TransactionSynchronizationManager.bindResource(entityManagerFactory, new EntityManagerHolder(entityManager));
            filterChain.doFilter(request, response);
        } finally {
            if (TransactionSynchronizationManager.hasResource(entityManagerFactory)) {
                TransactionSynchronizationManager.unbindResource(entityManagerFactory);
            }
            EntityManagerFactoryUtils.closeEntityManager(entityManager);
        }
    }

    /**
     * Spec 5.3: owner = own gym; branch admin = own gym and branch; member = own gym (rows are then
     * narrowed to the member by the services). Members get no branch filter because their records
     * keep the branch they were created at, and must stay visible after a branch transfer.
     */
    public void enableFiltersForRole(Session session, Role role, Long gymId, Long branchId) {
        session.disableFilter(TENANT_FILTER);
        session.disableFilter(BRANCH_FILTER);

        if (role == null || role == Role.PLATFORM_ADMIN) {
            return;
        }

        // A tenant role without a gym claim must never see unfiltered data: -1 matches no row.
        session.enableFilter(TENANT_FILTER).setParameter("gymId", gymId != null ? gymId : -1L);

        if (role == Role.BRANCH_ADMIN) {
            session.enableFilter(BRANCH_FILTER).setParameter("branchId", branchId != null ? branchId : -1L);
        }
    }
}
