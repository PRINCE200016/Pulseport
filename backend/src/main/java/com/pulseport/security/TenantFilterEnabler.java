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
 * <p>The filter rules live in {@link TenantHibernateFilters}. Transactions that open their own
 * EntityManager (REQUIRES_NEW, async threads) are covered by {@link TenantAwareJpaTransactionManager}.</p>
 *
 * <p>Note: {@code findById}/{@code EntityManager.find} bypass Hibernate filters by design;
 * services must check those results with {@link TenantGuard}.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TenantFilterEnabler extends OncePerRequestFilter {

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
            TenantHibernateFilters.apply(holder.getEntityManager().unwrap(Session.class), TenantContext.get());
            filterChain.doFilter(request, response);
            return;
        }

        EntityManager entityManager = entityManagerFactory.createEntityManager();
        try {
            TenantHibernateFilters.apply(entityManager.unwrap(Session.class), TenantContext.get());
            TransactionSynchronizationManager.bindResource(entityManagerFactory, new EntityManagerHolder(entityManager));
            filterChain.doFilter(request, response);
        } finally {
            if (TransactionSynchronizationManager.hasResource(entityManagerFactory)) {
                TransactionSynchronizationManager.unbindResource(entityManagerFactory);
            }
            EntityManagerFactoryUtils.closeEntityManager(entityManager);
        }
    }
}
